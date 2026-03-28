package spring.db.dbisolationlevel.position.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class PositionRepository {

    private final JdbcTemplate jdbcTemplate;

    public int findQuantity(long positionId) {
        Integer quantity = jdbcTemplate.queryForObject("""
                SELECT quantity
                FROM stock_position
                WHERE id = ?
                """, Integer.class, positionId);

        if (quantity == null) {
            throw new IllegalArgumentException("stock position not found. id=" + positionId);
        }

        return quantity;
    }

    public void updateQuantity(long positionId, int quantity) {
        int updatedRows = jdbcTemplate.update("""
                UPDATE stock_position
                SET quantity = ?
                WHERE id = ?
                """, quantity, positionId);

        if (updatedRows != 1) {
            throw new IllegalStateException("expected one position to be updated. id=" + positionId);
        }
    }
}
