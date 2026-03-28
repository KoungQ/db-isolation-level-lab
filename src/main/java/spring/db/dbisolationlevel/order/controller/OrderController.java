package spring.db.dbisolationlevel.order.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import spring.db.dbisolationlevel.order.dto.CreateOrderRequest;
import spring.db.dbisolationlevel.order.dto.CreateOrderResponse;
import spring.db.dbisolationlevel.order.dto.OpenOrderCountResponse;
import spring.db.dbisolationlevel.order.service.OrderService;

@RestController
@RequestMapping("/trade-orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;

    @GetMapping("/open-count")
    public OpenOrderCountResponse countOpenOrders(@RequestParam long accountId) {
        return new OpenOrderCountResponse(accountId, orderService.countOpenOrders(accountId));
    }

    @PostMapping
    public CreateOrderResponse createOpenOrder(@RequestBody CreateOrderRequest request) {
        orderService.createOpenOrder(
            request.orderId(),
            request.accountId(),
            request.stockCode(),
            request.side(),
            request.quantity(),
            request.price()
        );
        return new CreateOrderResponse(request.orderId(), request.accountId(), "OPEN");
    }

    @DeleteMapping("/{orderId}")
    public void deleteOrder(@PathVariable long orderId) {
        orderService.removeOrder(orderId);
    }
}
