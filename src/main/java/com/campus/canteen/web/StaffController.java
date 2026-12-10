package com.campus.canteen.web;

import com.campus.canteen.domain.FoodOrder;
import com.campus.canteen.domain.OrderStatus;
import com.campus.canteen.domain.TimeSlot;
import com.campus.canteen.repo.FoodOrderRepository;
import com.campus.canteen.repo.TimeSlotRepository;
import com.campus.canteen.security.AuthContext;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/staff")
public class StaffController {

    private final FoodOrderRepository orders;
    private final TimeSlotRepository slots;

    public StaffController(FoodOrderRepository orders, TimeSlotRepository slots) {
        this.orders = orders;
        this.slots = slots;
    }

    /** Kitchen queue: oldest first, only work that still needs doing. */
    @GetMapping("/queue")
    public List<Dtos.OrderView> queue() {
        AuthContext.requireRole("ADMIN", "STAFF");
        return orders.findByStatusInOrderByCreatedAtAsc(
                        List.of(OrderStatus.PLACED, OrderStatus.PREPARING, OrderStatus.READY))
                .stream().map(Dtos.OrderView::of).toList();
    }

    @GetMapping("/all")
    public List<Dtos.OrderView> all() {
        AuthContext.requireRole("ADMIN", "STAFF");
        return orders.findAll().stream()
                .sorted(Comparator.comparing(FoodOrder::getCreatedAt).reversed())
                .limit(100)
                .map(Dtos.OrderView::of)
                .toList();
    }

    @GetMapping("/report/today")
    public Dtos.ReportView today() {
        AuthContext.requireRole("ADMIN", "STAFF");
        ZoneId zone = ZoneId.systemDefault();
        Instant from = LocalDate.now(zone).atStartOfDay(zone).toInstant();
        Instant to = from.plusSeconds(24 * 3600);

        List<FoodOrder> today = orders.findByCreatedAtBetweenOrderByCreatedAtDesc(from, to).stream()
                .filter(o -> o.getStatus() != OrderStatus.CANCELLED)
                .toList();

        Map<String, long[]> qty = new LinkedHashMap<>();
        Map<String, BigDecimal> revenue = new LinkedHashMap<>();
        for (FoodOrder o : today) {
            o.getItems().forEach(i -> {
                qty.merge(i.getNameSnapshot(), new long[]{i.getQuantity()}, (a, b) -> new long[]{a[0] + b[0]});
                revenue.merge(i.getNameSnapshot(), i.getLineTotal(), BigDecimal::add);
            });
        }

        List<Dtos.TopItem> top = qty.entrySet().stream()
                .sorted((a, b) -> Long.compare(b.getValue()[0], a.getValue()[0]))
                .limit(5)
                .map(e -> new Dtos.TopItem(e.getKey(), e.getValue()[0],
                        revenue.getOrDefault(e.getKey(), BigDecimal.ZERO)))
                .toList();

        List<Dtos.SlotLoad> load = slots.findAllByOrderByStartTimeAsc().stream()
                .map(s -> new Dtos.SlotLoad(s.getLabel(), s.getBookedCount(), s.getCapacity()))
                .toList();

        BigDecimal revenueToday = today.stream().map(FoodOrder::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return new Dtos.ReportView(today.size(), revenueToday, orders.countActive(), top, load);
    }
}
