package spring.db.dbisolationlevel.order.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class OrderRepository {

    private final JdbcTemplate jdbcTemplate;

    public int countOpenOrders(long accountId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM trade_order
                WHERE account_id = ? AND status = 'OPEN'
                """, Integer.class, accountId);

        return count == null ? 0 : count;
    }

    public void insertOrder(long orderId, long accountId, String stockCode, String side, String status, int quantity, int price) {
        int updatedRows = jdbcTemplate.update("""
                INSERT INTO trade_order (id, account_id, stock_code, side, status, quantity, price)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, orderId, accountId, stockCode, side, status, quantity, price);

        if (updatedRows != 1) {
            throw new IllegalStateException("expected one order to be inserted. orderId=" + orderId);
        }
    }

    public void deleteOrder(long orderId) {
        jdbcTemplate.update("""
                DELETE FROM trade_order
                WHERE id = ?
                """, orderId);
    }
}
