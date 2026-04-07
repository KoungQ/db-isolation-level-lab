package spring.db.dbisolationlevel.balance.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import spring.db.dbisolationlevel.support.ScenarioMetricsPublisher;
import spring.db.dbisolationlevel.support.transaction.IsolationLevelOption;
import spring.db.dbisolationlevel.support.ScenarioIntegrationTest;

@ScenarioIntegrationTest
class BalanceNonRepeatableReadTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private BalanceService balanceService;

    @Autowired
    private DataSource dataSource;

    @Test
    void readUncommittedCanObserveNonRepeatableRead() throws Exception {
        assertAndPublish(IsolationLevelOption.READ_UNCOMMITTED, true);
    }

    @Test
    void readCommittedCanObserveNonRepeatableRead() throws Exception {
        assertAndPublish(IsolationLevelOption.READ_COMMITTED, true);
    }

    @Test
    void repeatableReadPreventsNonRepeatableRead() throws Exception {
        assertAndPublish(IsolationLevelOption.REPEATABLE_READ, false);
    }

    @Test
    void serializablePreventsNonRepeatableRead() throws Exception {
        assertAndPublish(IsolationLevelOption.SERIALIZABLE, false);
    }

    private void assertAndPublish(IsolationLevelOption isolationLevel, boolean expectedSilentAnomaly) throws Exception {
        Instant startedAt = Instant.now();
        NonRepeatableReadObservation observation = runScenario(1001L, 777777, isolationLevel);
        ScenarioMetricsPublisher.publish(
            "non-repeatable-read",
            isolationLevel.name(),
            getClass().getSimpleName(),
            Duration.between(startedAt, Instant.now()),
            observation.failureOccurred(),
            observation.nonRepeatableReadObserved()
        );
        assertNonRepeatableReadObserved(observation, expectedSilentAnomaly);
    }

    private NonRepeatableReadObservation runScenario(
        long accountId,
        int updatedAvailableCash,
        IsolationLevelOption isolationLevel
    ) throws Exception {
        int initialAvailableCash = balanceService.getAvailableCash(accountId);

        CountDownLatch firstReadCompleted = new CountDownLatch(1);
        CountDownLatch updateCommitted = new CountDownLatch(1);

        TransactionTemplate transactionA = new TransactionTemplate(transactionManager);
        transactionA.setIsolationLevel(isolationLevel.value());

        TransactionTemplate transactionB = new TransactionTemplate(transactionManager);
        transactionB.setIsolationLevel(TransactionTemplate.ISOLATION_READ_COMMITTED);

        ExecutorService executorService = Executors.newFixedThreadPool(2);
        AtomicReference<Throwable> transactionAFailure = new AtomicReference<>();
        AtomicReference<Throwable> transactionBFailure = new AtomicReference<>();

        try {
            Future<int[]> transactionAResult = executorService.submit(() -> {
                try {
                    return transactionA.execute(status -> {
                        Connection connection = DataSourceUtils.getConnection(dataSource);
                        int firstRead = balanceService.getAvailableCash(accountId);
                        firstReadCompleted.countDown();
                        await(updateCommitted, "transaction A waiting for transaction B commit");
                        int secondRead = balanceService.getAvailableCash(accountId);
                        return new int[] {firstRead, secondRead, resolveIsolationLevel(connection)};
                    });
                } catch (Throwable throwable) {
                    transactionAFailure.set(throwable);
                    return null;
                }
            });

            Future<Void> transactionBResult = executorService.submit(() -> {
                try {
                    await(firstReadCompleted, "transaction B waiting for transaction A first read");
                    transactionB.executeWithoutResult(status ->
                        balanceService.updateAvailableCash(accountId, updatedAvailableCash)
                    );
                    updateCommitted.countDown();
                } catch (Throwable throwable) {
                    transactionBFailure.set(throwable);
                    updateCommitted.countDown();
                }
                return null;
            });

            int[] reads = getWithinTimeout(transactionAResult, transactionAFailure);
            getWithinTimeout(transactionBResult, transactionBFailure);

            return new NonRepeatableReadObservation(
                databaseProductName(),
                isolationLevel.name(),
                accountId,
                initialAvailableCash,
                updatedAvailableCash,
                reads == null ? null : reads[0],
                reads == null ? null : reads[1],
                reads == null ? null : isolationName(reads[2]),
                transactionAFailure.get(),
                transactionBFailure.get()
            );
        } finally {
            executorService.shutdownNow();
            balanceService.updateAvailableCash(accountId, initialAvailableCash);
        }
    }

    private <T> T getWithinTimeout(Future<T> future, AtomicReference<Throwable> failureRef) throws Exception {
        try {
            return future.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        } catch (TimeoutException exception) {
            failureRef.compareAndSet(null, exception);
            future.cancel(true);
            return null;
        }
    }

    private void await(CountDownLatch latch, String message) {
        try {
            if (!latch.await(TIMEOUT.toSeconds(), TimeUnit.SECONDS)) {
                throw new IllegalStateException("timeout while " + message);
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted while " + message, exception);
        }
    }

    private String databaseProductName() {
        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData metaData = connection.getMetaData();
            return metaData.getDatabaseProductName();
        } catch (SQLException exception) {
            throw new IllegalStateException("failed to resolve database product name", exception);
        }
    }

    private String isolationName(int isolationLevel) {
        return switch (isolationLevel) {
            case Connection.TRANSACTION_READ_UNCOMMITTED -> "READ_UNCOMMITTED";
            case Connection.TRANSACTION_READ_COMMITTED -> "READ_COMMITTED";
            case Connection.TRANSACTION_REPEATABLE_READ -> "REPEATABLE_READ";
            case Connection.TRANSACTION_SERIALIZABLE -> "SERIALIZABLE";
            default -> "UNKNOWN(" + isolationLevel + ")";
        };
    }

    private int resolveIsolationLevel(Connection connection) {
        try {
            return connection.getTransactionIsolation();
        } catch (SQLException exception) {
            throw new IllegalStateException("failed to resolve transaction isolation", exception);
        }
    }

    private record NonRepeatableReadObservation(
        String database,
        String isolationLevel,
        long accountId,
        int initialAvailableCash,
        int updatedAvailableCash,
        Integer firstRead,
        Integer secondRead,
        String actualTransactionIsolation,
        Throwable transactionAFailure,
        Throwable transactionBFailure
    ) {
        private boolean nonRepeatableReadObserved() {
            if (firstRead == null || secondRead == null) {
                return false;
            }
            return !Objects.equals(firstRead, secondRead);
        }

        private boolean protectionObserved() {
            return transactionAFailure != null || transactionBFailure != null || !nonRepeatableReadObserved();
        }

        private boolean failureOccurred() {
            return transactionAFailure != null || transactionBFailure != null;
        }
    }

    private void assertNonRepeatableReadObserved(NonRepeatableReadObservation observation, boolean expected) {
        if (observation.firstRead() != null) {
            assertThat(observation.firstRead()).isEqualTo(observation.initialAvailableCash());
        }
        if (expected) {
            assertThat(observation.secondRead()).isEqualTo(observation.updatedAvailableCash());
            assertThat(observation.nonRepeatableReadObserved()).isTrue();
            return;
        }
        assertThat(observation.protectionObserved())
            .describedAs(
                "database=%s requestedIsolation=%s actualIsolation=%s firstRead=%s secondRead=%s failureA=%s failureB=%s",
                observation.database(),
                observation.isolationLevel(),
                observation.actualTransactionIsolation(),
                observation.firstRead(),
                observation.secondRead(),
                observation.transactionAFailure(),
                observation.transactionBFailure()
            )
            .isTrue();
        if (observation.secondRead() != null && observation.firstRead() != null) {
            assertThat(observation.secondRead()).isEqualTo(observation.firstRead());
            assertThat(observation.nonRepeatableReadObserved()).isFalse();
        }
    }
}
