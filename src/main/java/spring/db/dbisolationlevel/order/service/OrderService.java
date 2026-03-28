package spring.db.dbisolationlevel.order.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import spring.db.dbisolationlevel.order.repository.OrderRepository;

@Service
@RequiredArgsConstructor
public class OrderService {

    private final OrderRepository orderRepository;

    public int countOpenOrders(long accountId) {
        return orderRepository.countOpenOrders(accountId);
    }

    public void createOpenOrder(long orderId, long accountId, String stockCode, String side, int quantity, int price) {
        orderRepository.insertOrder(orderId, accountId, stockCode, side, "OPEN", quantity, price);
    }

    public void removeOrder(long orderId) {
        orderRepository.deleteOrder(orderId);
    }
}
