package spring.db.dbisolationlevel.balance.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class BalanceRepository {

    private final JdbcTemplate jdbcTemplate;

    public int findAvailableCashByAccountId(long accountId) {
        Integer availableCash = jdbcTemplate.queryForObject("""
                SELECT available_cash
                FROM cash_balance
                WHERE account_id = ?
                """, Integer.class, accountId);

        if (availableCash == null) {
            throw new IllegalArgumentException("cash balance not found. accountId=" + accountId);
        }

        return availableCash;
    }

    public void updateAvailableCash(long accountId, int availableCash) {
        int updatedRows = jdbcTemplate.update("""
                UPDATE cash_balance
                SET available_cash = ?
                WHERE account_id = ?
                """, availableCash, accountId);

        if (updatedRows != 1) {
            throw new IllegalStateException("expected one row to be updated. accountId=" + accountId);
        }
    }
}
