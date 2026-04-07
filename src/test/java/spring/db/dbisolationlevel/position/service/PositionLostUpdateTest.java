package spring.db.dbisolationlevel.position.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import spring.db.dbisolationlevel.support.ScenarioIntegrationTest;
import spring.db.dbisolationlevel.support.ScenarioMetricsPublisher;
import spring.db.dbisolationlevel.support.transaction.IsolationLevelOption;

@ScenarioIntegrationTest
class PositionLostUpdateTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(5);
    private static final long POSITION_ID = 1L;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private PositionService positionService;

    @Test
    void readUncommittedCanLoseAnUpdate() throws Exception {
        LostUpdateObservation observation = runMeasuredScenario(IsolationLevelOption.READ_UNCOMMITTED);

        assertThat(observation.failureOccurred()).isFalse();
        assertThat(observation.lostUpdateObserved()).isTrue();
    }

    @Test
    void readCommittedCanLoseAnUpdate() throws Exception {
        LostUpdateObservation observation = runMeasuredScenario(IsolationLevelOption.READ_COMMITTED);

        assertThat(observation.failureOccurred()).isFalse();
        assertThat(observation.lostUpdateObserved()).isTrue();
    }

    @Test
    void repeatableReadDependsOnDatabaseBehavior() throws Exception {
        LostUpdateObservation observation = runMeasuredScenario(IsolationLevelOption.REPEATABLE_READ);

        if (observation.isPostgreSql()) {
            assertThat(observation.failureOccurred()).isTrue();
            return;
        }
        assertThat(observation.lostUpdateObserved()).isTrue();
    }

    @Test
    void serializableShouldNotSilentlyAllowLostUpdate() throws Exception {
        LostUpdateObservation observation = runMeasuredScenario(IsolationLevelOption.SERIALIZABLE);

        if (observation.isPostgreSql()) {
            assertThat(observation.failureOccurred()).isTrue();
            return;
        }
        assertThat(observation.failureOccurred() || !observation.lostUpdateObserved()).isTrue();
    }

    private LostUpdateObservation runMeasuredScenario(IsolationLevelOption isolationLevel) throws Exception {
        Instant startedAt = Instant.now();
        LostUpdateObservation observation = runScenario(isolationLevel);
        ScenarioMetricsPublisher.publish(
            "lost-update",
            isolationLevel.name(),
            getClass().getSimpleName(),
            Duration.between(startedAt, Instant.now()),
            observation.failureOccurred(),
            observation.lostUpdateObserved() && !observation.failureOccurred()
        );
        return observation;
    }

    private LostUpdateObservation runScenario(IsolationLevelOption isolationLevel) throws Exception {
        int initialQuantity = positionService.getQuantity(POSITION_ID);
        String database = System.getProperty("it.profile", "").contains("mysql") ? "MySQL" : "PostgreSQL";

        CountDownLatch readsCompleted = new CountDownLatch(2);
        CountDownLatch updatesAllowed = new CountDownLatch(1);

        TransactionTemplate transactionA = new TransactionTemplate(transactionManager);
        transactionA.setIsolationLevel(isolationLevel.value());

        TransactionTemplate transactionB = new TransactionTemplate(transactionManager);
        transactionB.setIsolationLevel(isolationLevel.value());

        ExecutorService executorService = Executors.newFixedThreadPool(2);

        Throwable[] failures = new Throwable[2];
        try {
            Future<Integer> transactionAResult = executorService.submit(() -> {
                try {
                    return transactionA.execute(status -> {
                        int quantity = positionService.getQuantity(POSITION_ID);
                        readsCompleted.countDown();
                        await(updatesAllowed, "transaction A waiting for updates");
                        int updatedQuantity = quantity - 2;
                        positionService.updateQuantity(POSITION_ID, updatedQuantity);
                        return updatedQuantity;
                    });
                } catch (Throwable throwable) {
                    failures[0] = throwable;
                    return null;
                }
            });

            Future<Integer> transactionBResult = executorService.submit(() -> {
                try {
                    return transactionB.execute(status -> {
                        int quantity = positionService.getQuantity(POSITION_ID);
                        readsCompleted.countDown();
                        await(updatesAllowed, "transaction B waiting for updates");
                        int updatedQuantity = quantity - 3;
                        positionService.updateQuantity(POSITION_ID, updatedQuantity);
                        return updatedQuantity;
                    });
                } catch (Throwable throwable) {
                    failures[1] = throwable;
                    return null;
                }
            });

            await(readsCompleted, "both transactions reading before update");
            updatesAllowed.countDown();

            Integer transactionAQuantity = getWithinTimeout(transactionAResult, failures, 0);
            Integer transactionBQuantity = getWithinTimeout(transactionBResult, failures, 1);
            int finalQuantity = positionService.getQuantity(POSITION_ID);

            return new LostUpdateObservation(
                database,
                isolationLevel,
                initialQuantity,
                finalQuantity,
                transactionAQuantity,
                transactionBQuantity,
                failures[0],
                failures[1]
            );
        } finally {
            executorService.shutdownNow();
            positionService.updateQuantity(POSITION_ID, initialQuantity);
        }
    }

    private Integer getWithinTimeout(Future<Integer> future, Throwable[] failures, int failureIndex) throws Exception {
        try {
            return future.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        } catch (TimeoutException exception) {
            failures[failureIndex] = exception;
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

    private record LostUpdateObservation(
        String database,
        IsolationLevelOption isolationLevel,
        int initialQuantity,
        int finalQuantity,
        Integer transactionAQuantity,
        Integer transactionBQuantity,
        Throwable transactionAFailure,
        Throwable transactionBFailure
    ) {
        private boolean lostUpdateObserved() {
            if (failureOccurred()) {
                return false;
            }
            return finalQuantity != initialQuantity - 5;
        }

        private boolean failureOccurred() {
            return transactionAFailure != null || transactionBFailure != null;
        }

        private boolean isPostgreSql() {
            return "PostgreSQL".equalsIgnoreCase(database);
        }
    }
}
