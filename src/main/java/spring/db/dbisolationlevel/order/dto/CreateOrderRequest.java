package spring.db.dbisolationlevel.order.dto;

public record CreateOrderRequest(
    long orderId,
    long accountId,
    String stockCode,
    String side,
    int quantity,
    int price
) {
}
