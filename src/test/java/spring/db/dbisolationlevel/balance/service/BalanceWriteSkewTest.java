package spring.db.dbisolationlevel.balance.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import spring.db.dbisolationlevel.support.ScenarioIntegrationTest;
import spring.db.dbisolationlevel.support.ScenarioMetricsPublisher;
import spring.db.dbisolationlevel.support.transaction.IsolationLevelOption;

@ScenarioIntegrationTest
class BalanceWriteSkewTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(5);
    private static final long FIRST_ACCOUNT_ID = 1001L;
    private static final long SECOND_ACCOUNT_ID = 1002L;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private BalanceService balanceService;

    @Test
    void readUncommittedCanAllowWriteSkew() throws Exception {
        WriteSkewObservation observation = runMeasuredScenario(IsolationLevelOption.READ_UNCOMMITTED);

        assertThat(observation.failureOccurred()).isFalse();
        assertThat(observation.invariantBroken()).isTrue();
    }

    @Test
    void readCommittedCanAllowWriteSkew() throws Exception {
        WriteSkewObservation observation = runMeasuredScenario(IsolationLevelOption.READ_COMMITTED);

        assertThat(observation.failureOccurred()).isFalse();
        assertThat(observation.invariantBroken()).isTrue();
    }

    @Test
    void repeatableReadCanStillAllowWriteSkew() throws Exception {
        WriteSkewObservation observation = runMeasuredScenario(IsolationLevelOption.REPEATABLE_READ);

        assertThat(observation.failureOccurred()).isFalse();
        assertThat(observation.invariantBroken()).isTrue();
    }

    @Test
    void serializableShouldPreventSilentWriteSkew() throws Exception {
        WriteSkewObservation observation = runMeasuredScenario(IsolationLevelOption.SERIALIZABLE);

        assertThat(observation.failureOccurred() || !observation.invariantBroken()).isTrue();
    }

    private WriteSkewObservation runMeasuredScenario(IsolationLevelOption isolationLevel) throws Exception {
        Instant startedAt = Instant.now();
        WriteSkewObservation observation = runScenario(isolationLevel);
        ScenarioMetricsPublisher.publish(
            "write-skew",
            isolationLevel.name(),
            getClass().getSimpleName(),
            Duration.between(startedAt, Instant.now()),
            observation.failureOccurred(),
            observation.invariantBroken() && !observation.failureOccurred()
        );
        return observation;
    }

    private WriteSkewObservation runScenario(IsolationLevelOption isolationLevel) throws Exception {
        int initialFirstBalance = balanceService.getAvailableCash(FIRST_ACCOUNT_ID);
        int initialSecondBalance = balanceService.getAvailableCash(SECOND_ACCOUNT_ID);

        CountDownLatch readsCompleted = new CountDownLatch(2);
        CountDownLatch updatesAllowed = new CountDownLatch(1);

        TransactionTemplate transactionA = new TransactionTemplate(transactionManager);
        transactionA.setIsolationLevel(isolationLevel.value());

        TransactionTemplate transactionB = new TransactionTemplate(transactionManager);
        transactionB.setIsolationLevel(isolationLevel.value());

        ExecutorService executorService = Executors.newFixedThreadPool(2);
        AtomicReference<Throwable> transactionAFailure = new AtomicReference<>();
        AtomicReference<Throwable> transactionBFailure = new AtomicReference<>();

        try {
            Future<Void> transactionAResult = executorService.submit(() -> {
                try {
                    transactionA.executeWithoutResult(status -> {
                        int combinedBalance =
                            balanceService.getAvailableCash(FIRST_ACCOUNT_ID) + balanceService.getAvailableCash(SECOND_ACCOUNT_ID);
                        readsCompleted.countDown();
                        await(updatesAllowed, "transaction A waiting for concurrent update");
                        if (combinedBalance >= 1800000) {
                            balanceService.updateAvailableCash(FIRST_ACCOUNT_ID, 800000);
                        }
                    });
                } catch (Throwable throwable) {
                    transactionAFailure.set(throwable);
                }
                return null;
            });

            Future<Void> transactionBResult = executorService.submit(() -> {
                try {
                    transactionB.executeWithoutResult(status -> {
                        int combinedBalance =
                            balanceService.getAvailableCash(FIRST_ACCOUNT_ID) + balanceService.getAvailableCash(SECOND_ACCOUNT_ID);
                        readsCompleted.countDown();
                        await(updatesAllowed, "transaction B waiting for concurrent update");
                        if (combinedBalance >= 1800000) {
                            balanceService.updateAvailableCash(SECOND_ACCOUNT_ID, 700000);
                        }
                    });
                } catch (Throwable throwable) {
                    transactionBFailure.set(throwable);
                }
                return null;
            });

            await(readsCompleted, "both transactions checking invariant");
            updatesAllowed.countDown();

            transactionAResult.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
            transactionBResult.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);

            int finalCombinedBalance =
                balanceService.getAvailableCash(FIRST_ACCOUNT_ID) + balanceService.getAvailableCash(SECOND_ACCOUNT_ID);

            return new WriteSkewObservation(
                isolationLevel,
                finalCombinedBalance,
                transactionAFailure.get(),
                transactionBFailure.get()
            );
        } finally {
            executorService.shutdownNow();
            balanceService.updateAvailableCash(FIRST_ACCOUNT_ID, initialFirstBalance);
            balanceService.updateAvailableCash(SECOND_ACCOUNT_ID, initialSecondBalance);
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

    private record WriteSkewObservation(
        IsolationLevelOption isolationLevel,
        int finalCombinedBalance,
        Throwable transactionAFailure,
        Throwable transactionBFailure
    ) {
        private boolean invariantBroken() {
            return finalCombinedBalance < 1800000;
        }

        private boolean failureOccurred() {
            return transactionAFailure != null || transactionBFailure != null;
        }
    }
}
