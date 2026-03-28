package spring.db.dbisolationlevel.order.dto;

public record CreateOrderResponse(long orderId, long accountId, String status) {
}
