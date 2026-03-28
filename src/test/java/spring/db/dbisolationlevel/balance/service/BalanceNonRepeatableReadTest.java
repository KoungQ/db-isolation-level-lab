package spring.db.dbisolationlevel.balance.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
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
        assertNonRepeatableReadObserved(runScenario(1001L, 777777, IsolationLevelOption.READ_UNCOMMITTED), true);
    }

    @Test
    void readCommittedCanObserveNonRepeatableRead() throws Exception {
        assertNonRepeatableReadObserved(runScenario(1001L, 777777, IsolationLevelOption.READ_COMMITTED), true);
    }

    @Test
    void repeatableReadPreventsNonRepeatableRead() throws Exception {
        assertNonRepeatableReadObserved(runScenario(1001L, 777777, IsolationLevelOption.REPEATABLE_READ), false);
    }

    @Test
    void serializablePreventsNonRepeatableRead() throws Exception {
        assertNonRepeatableReadObserved(runScenario(1001L, 777777, IsolationLevelOption.SERIALIZABLE), false);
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

        try {
            Future<int[]> transactionAResult = executorService.submit(() -> transactionA.execute(status -> {
                int firstRead = balanceService.getAvailableCash(accountId);
                firstReadCompleted.countDown();
                await(updateCommitted, "transaction A waiting for transaction B commit");
                int secondRead = balanceService.getAvailableCash(accountId);
                return new int[] {firstRead, secondRead};
            }));

            Future<Void> transactionBResult = executorService.submit(() -> {
                await(firstReadCompleted, "transaction B waiting for transaction A first read");
                transactionB.executeWithoutResult(status ->
                    balanceService.updateAvailableCash(accountId, updatedAvailableCash)
                );
                updateCommitted.countDown();
                return null;
            });

            int[] reads = transactionAResult.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
            transactionBResult.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);

            return new NonRepeatableReadObservation(
                databaseProductName(),
                isolationLevel.name(),
                accountId,
                initialAvailableCash,
                updatedAvailableCash,
                reads[0],
                reads[1]
            );
        } finally {
            executorService.shutdownNow();
            balanceService.updateAvailableCash(accountId, initialAvailableCash);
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

    private record NonRepeatableReadObservation(
        String database,
        String isolationLevel,
        long accountId,
        int initialAvailableCash,
        int updatedAvailableCash,
        int firstRead,
        int secondRead
    ) {
        private boolean nonRepeatableReadObserved() {
            return firstRead != secondRead;
        }
    }

    private void assertNonRepeatableReadObserved(NonRepeatableReadObservation observation, boolean expected) {
        assertThat(observation.firstRead()).isEqualTo(observation.initialAvailableCash());
        if (expected) {
            assertThat(observation.secondRead()).isEqualTo(observation.updatedAvailableCash());
            assertThat(observation.nonRepeatableReadObserved()).isTrue();
            return;
        }
        assertThat(observation.secondRead()).isEqualTo(observation.firstRead());
        assertThat(observation.nonRepeatableReadObserved()).isFalse();
    }
}
