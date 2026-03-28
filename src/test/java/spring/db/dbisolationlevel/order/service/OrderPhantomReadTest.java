package spring.db.dbisolationlevel.order.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import spring.db.dbisolationlevel.support.ScenarioIntegrationTest;
import spring.db.dbisolationlevel.support.transaction.IsolationLevelOption;

@ScenarioIntegrationTest
class OrderPhantomReadTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(5);
    private static final long ACCOUNT_ID = 1001L;
    private static final long INSERTED_ORDER_ID = 900001L;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private OrderService orderService;

    @Test
    void readUncommittedCanObservePhantomRead() throws Exception {
        assertPhantomReadObserved(IsolationLevelOption.READ_UNCOMMITTED, true);
    }

    @Test
    void readCommittedCanObservePhantomRead() throws Exception {
        assertPhantomReadObserved(IsolationLevelOption.READ_COMMITTED, true);
    }

    @Test
    void repeatableReadPreventsPhantomRead() throws Exception {
        assertPhantomReadObserved(IsolationLevelOption.REPEATABLE_READ, false);
    }

    @Test
    void serializablePreventsPhantomRead() throws Exception {
        assertPhantomReadObserved(IsolationLevelOption.SERIALIZABLE, false);
    }

    private void assertPhantomReadObserved(IsolationLevelOption isolationLevel, boolean expected) throws Exception {
        int initialCount = orderService.countOpenOrders(ACCOUNT_ID);

        CountDownLatch firstReadCompleted = new CountDownLatch(1);
        CountDownLatch insertCommitted = new CountDownLatch(1);

        TransactionTemplate transactionA = new TransactionTemplate(transactionManager);
        transactionA.setIsolationLevel(isolationLevel.value());

        TransactionTemplate transactionB = new TransactionTemplate(transactionManager);
        transactionB.setIsolationLevel(TransactionTemplate.ISOLATION_READ_COMMITTED);

        ExecutorService executorService = Executors.newFixedThreadPool(2);

        try {
            Future<int[]> transactionAResult = executorService.submit(() -> transactionA.execute(status -> {
                int firstRead = orderService.countOpenOrders(ACCOUNT_ID);
                firstReadCompleted.countDown();
                await(insertCommitted, "transaction A waiting for inserted order commit");
                int secondRead = orderService.countOpenOrders(ACCOUNT_ID);
                return new int[] {firstRead, secondRead};
            }));

            Future<Void> transactionBResult = executorService.submit(() -> {
                await(firstReadCompleted, "transaction B waiting for transaction A first read");
                transactionB.executeWithoutResult(status ->
                    orderService.createOpenOrder(INSERTED_ORDER_ID, ACCOUNT_ID, "005930", "BUY", 1, 70000)
                );
                insertCommitted.countDown();
                return null;
            });

            int[] reads = transactionAResult.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
            transactionBResult.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);

            assertThat(reads[0]).isEqualTo(initialCount);
            if (expected) {
                assertThat(reads[1]).isEqualTo(initialCount + 1);
            } else {
                assertThat(reads[1]).isEqualTo(initialCount);
            }
        } finally {
            executorService.shutdownNow();
            orderService.removeOrder(INSERTED_ORDER_ID);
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
}
