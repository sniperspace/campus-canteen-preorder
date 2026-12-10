package com.campus.canteen.web;

import com.campus.canteen.domain.FoodOrder;
import com.campus.canteen.domain.OrderStatus;
import com.campus.canteen.domain.PaymentMethod;
import com.campus.canteen.repo.FoodOrderRepository;
import com.campus.canteen.security.ApiException;
import com.campus.canteen.security.AuthContext;
import com.campus.canteen.service.OrderService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;
    private final FoodOrderRepository orders;

    public OrderController(OrderService orderService, FoodOrderRepository orders) {
        this.orderService = orderService;
        this.orders = orders;
    }

    @PostMapping
    public Dtos.OrderView place(@Valid @RequestBody Dtos.PlaceOrderRequest req,
                                @RequestHeader(value = "Idempotency-Key", required = false) String idemHeader) {
        Long userId = AuthContext.requireUserId();
        String key = (idemHeader != null && !idemHeader.isBlank()) ? idemHeader : req.idempotencyKey();
        PaymentMethod method = "CASH".equalsIgnoreCase(req.paymentMethod()) ? PaymentMethod.CASH : PaymentMethod.WALLET;

        List<OrderService.CartLine> lines = req.items().stream()
                .map(i -> new OrderService.CartLine(i.menuItemId(), i.quantity()))
                .toList();

        FoodOrder order = orderService.placeOrder(userId, req.slotId(), lines, method, req.notes(), key);
        return Dtos.OrderView.of(order);
    }

    @GetMapping("/mine")
    public List<Dtos.OrderView> mine() {
        Long userId = AuthContext.requireUserId();
        return orders.findByUserIdOrderByCreatedAtDesc(userId).stream().map(Dtos.OrderView::of).toList();
    }

    @GetMapping("/{id}")
    public Dtos.OrderView one(@PathVariable Long id) {
        Long userId = AuthContext.requireUserId();
        String role = AuthContext.get().role();
        FoodOrder order = orders.findById(id)
                .orElseThrow(() -> new ApiException(404, "ORDER_NOT_FOUND", "Order not found"));
        boolean staff = "ADMIN".equals(role) || "STAFF".equals(role);
        if (!staff && !order.getUser().getId().equals(userId))
            throw new ApiException(403, "NOT_YOUR_ORDER", "This order belongs to another student");
        return Dtos.OrderView.of(order);
    }

    @PostMapping("/{id}/cancel")
    public Dtos.OrderView cancel(@PathVariable Long id) {
        Long userId = AuthContext.requireUserId();
        String role = AuthContext.get().role();
        boolean staff = "ADMIN".equals(role) || "STAFF".equals(role);
        return Dtos.OrderView.of(orderService.cancel(userId, id, staff));
    }

    @PatchMapping("/{id}/status")
    public Dtos.OrderView status(@PathVariable Long id, @Valid @RequestBody Dtos.StatusUpdate req) {
        AuthContext.requireRole("ADMIN", "STAFF");
        OrderStatus next;
        try {
            next = OrderStatus.valueOf(req.status().trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new ApiException(400, "BAD_STATUS", "Unknown status: " + req.status());
        }
        return Dtos.OrderView.of(orderService.advance(id, next));
    }
}
