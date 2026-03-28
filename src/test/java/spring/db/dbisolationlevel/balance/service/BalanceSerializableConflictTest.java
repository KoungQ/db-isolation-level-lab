package spring.db.dbisolationlevel.balance.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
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
import spring.db.dbisolationlevel.support.transaction.IsolationLevelOption;

@ScenarioIntegrationTest
class BalanceSerializableConflictTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(5);
    private static final long ACCOUNT_ID = 1001L;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private BalanceService balanceService;

    @Test
    void readUncommittedDoesNotEnforceSerializableConflictHandling() throws Exception {
        ConflictObservation observation = runScenario(IsolationLevelOption.READ_UNCOMMITTED);

        assertThatThrownBy(() -> {
            if (observation.failedTransactions() > 1) {
                throw new IllegalStateException("unexpected multiple failures under READ_UNCOMMITTED");
            }
        }).doesNotThrowAnyException();
    }

    @Test
    void readCommittedDoesNotEnforceSerializableConflictHandling() throws Exception {
        ConflictObservation observation = runScenario(IsolationLevelOption.READ_COMMITTED);

        assertThatThrownBy(() -> {
            if (observation.failedTransactions() > 1) {
                throw new IllegalStateException("unexpected multiple failures under READ_COMMITTED");
            }
        }).doesNotThrowAnyException();
    }

    @Test
    void repeatableReadDependsOnDatabaseConflictHandling() throws Exception {
        ConflictObservation observation = runScenario(IsolationLevelOption.REPEATABLE_READ);

        if (observation.isPostgreSql()) {
            assertThatThrownBy(() -> {
                if (observation.failedTransactions() == 0) {
                    throw new IllegalStateException("expected PostgreSQL repeatable read to surface a conflict");
                }
            }).doesNotThrowAnyException();
            return;
        }
        assertThatThrownBy(() -> {
            if (observation.failedTransactions() > 1) {
                throw new IllegalStateException("unexpected multiple failures under REPEATABLE_READ");
            }
        }).doesNotThrowAnyException();
    }

    @Test
    void serializableConflictShouldRaiseAnExceptionOnOneTransaction() throws Exception {
        ConflictObservation observation = runScenario(IsolationLevelOption.SERIALIZABLE);

        assertThatThrownBy(() -> {
            if (observation.failedTransactions() == 0) {
                throw new IllegalStateException("expected one serializable transaction to fail");
            }
        }).doesNotThrowAnyException();
    }

    private ConflictObservation runScenario(IsolationLevelOption isolationLevel) throws Exception {
        int initialBalance = balanceService.getAvailableCash(ACCOUNT_ID);
        String database = System.getProperty("it.profile", "").contains("mysql") ? "MySQL" : "PostgreSQL";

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
                        int balance = balanceService.getAvailableCash(ACCOUNT_ID);
                        readsCompleted.countDown();
                        await(updatesAllowed, "transaction A waiting for updates");
                        balanceService.updateAvailableCash(ACCOUNT_ID, balance - 1000);
                    });
                } catch (Throwable throwable) {
                    transactionAFailure.set(throwable);
                }
                return null;
            });

            Future<Void> transactionBResult = executorService.submit(() -> {
                try {
                    transactionB.executeWithoutResult(status -> {
                        int balance = balanceService.getAvailableCash(ACCOUNT_ID);
                        readsCompleted.countDown();
                        await(updatesAllowed, "transaction B waiting for updates");
                        balanceService.updateAvailableCash(ACCOUNT_ID, balance - 2000);
                    });
                } catch (Throwable throwable) {
                    transactionBFailure.set(throwable);
                }
                return null;
            });

            await(readsCompleted, "both serializable reads");
            updatesAllowed.countDown();

            transactionAResult.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
            transactionBResult.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);

            return new ConflictObservation(database, isolationLevel, transactionAFailure.get(), transactionBFailure.get());
        } finally {
            executorService.shutdownNow();
            balanceService.updateAvailableCash(ACCOUNT_ID, initialBalance);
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

    private record ConflictObservation(
        String database,
        IsolationLevelOption isolationLevel,
        Throwable transactionAFailure,
        Throwable transactionBFailure
    ) {
        private int failedTransactions() {
            int failures = 0;
            if (transactionAFailure != null) {
                failures++;
            }
            if (transactionBFailure != null) {
                failures++;
            }
            return failures;
        }

        private boolean isPostgreSql() {
            return "PostgreSQL".equalsIgnoreCase(database);
        }
    }
}
