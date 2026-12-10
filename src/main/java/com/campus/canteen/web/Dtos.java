package com.campus.canteen.web;

import com.campus.canteen.domain.*;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** All request/response shapes in one place, as records. */
public final class Dtos {
    private Dtos() {}

    // ---------- auth ----------
    public record RegisterRequest(
            @NotBlank @Size(max = 80) String name,
            @NotBlank @Email String email,
            @NotBlank @Size(min = 6, max = 72) String password) {}

    public record LoginRequest(@NotBlank String email, @NotBlank String password) {}

    public record UserView(Long id, String name, String email, String role, BigDecimal walletBalance) {
        public static UserView of(AppUser u) {
            return new UserView(u.getId(), u.getName(), u.getEmail(), u.getRole().name(), u.getWalletBalance());
        }
    }

    public record AuthResponse(String token, UserView user) {}

    // ---------- menu ----------
    public record CategoryView(Long id, String name) {
        public static CategoryView of(Category c) { return new CategoryView(c.getId(), c.getName()); }
    }

    public record MenuItemView(Long id, String name, String description, BigDecimal price,
                               Long categoryId, String categoryName, boolean veg, boolean available,
                               int stockCount, int prepMinutes) {
        public static MenuItemView of(MenuItem m) {
            return new MenuItemView(m.getId(), m.getName(), m.getDescription(), m.getPrice(),
                    m.getCategory().getId(), m.getCategory().getName(), m.isVeg(), m.isAvailable(),
                    m.getStockCount(), m.getPrepMinutes());
        }
    }

    public record MenuItemUpsert(
            @NotBlank @Size(max = 80) String name,
            @Size(max = 200) String description,
            @NotNull @DecimalMin("1.00") @DecimalMax("10000.00") BigDecimal price,
            @NotNull Long categoryId,
            boolean veg,
            boolean available,
            @Min(0) @Max(500) int stockCount,
            @Min(0) @Max(120) int prepMinutes) {}

    public record StockUpdate(@Min(0) @Max(500) Integer stockCount, Boolean available) {}

    // ---------- slots ----------
    public record SlotView(Long id, String label, String startTime, String endTime,
                           int capacity, int bookedCount, int remaining, boolean openForBooking) {
        public static SlotView of(TimeSlot s, boolean open) {
            return new SlotView(s.getId(), s.getLabel(), s.getStartTime().toString(), s.getEndTime().toString(),
                    s.getCapacity(), s.getBookedCount(), Math.max(0, s.getCapacity() - s.getBookedCount()), open);
        }
    }

    // ---------- orders ----------
    public record CartLineRequest(@NotNull Long menuItemId, @Min(1) @Max(10) int quantity) {}

    public record PlaceOrderRequest(
            @NotNull Long slotId,
            @NotEmpty @Size(max = 15) List<CartLineRequest> items,
            String paymentMethod,          // WALLET | CASH
            @Size(max = 200) String notes,
            String idempotencyKey) {}

    public record OrderLineView(Long menuItemId, String name, BigDecimal unitPrice, int quantity, BigDecimal lineTotal) {
        public static OrderLineView of(OrderItem i) {
            return new OrderLineView(i.getMenuItemId(), i.getNameSnapshot(), i.getUnitPriceSnapshot(),
                    i.getQuantity(), i.getLineTotal());
        }
    }

    public record OrderView(Long id, String studentName, String pickupCode, String status,
                            String paymentMethod, BigDecimal totalAmount, Instant createdAt,
                            String slotLabel, String notes, List<OrderLineView> items) {
        public static OrderView of(FoodOrder o) {
            return new OrderView(o.getId(), o.getUser().getName(), o.getPickupCode(), o.getStatus().name(),
                    o.getPaymentMethod().name(), o.getTotalAmount(), o.getCreatedAt(),
                    o.getSlot().getLabel(), o.getNotes(),
                    o.getItems().stream().map(OrderLineView::of).toList());
        }
    }

    public record StatusUpdate(@NotBlank String status) {}

    // ---------- wallet ----------
    public record TopUpRequest(@NotNull @DecimalMin("10.00") @DecimalMax("5000.00") BigDecimal amount) {}

    public record WalletView(BigDecimal balance, List<TxnView> txns) {}

    public record TxnView(String type, BigDecimal amount, BigDecimal balanceAfter, String reference, Instant createdAt) {
        public static TxnView of(WalletTxn t) {
            return new TxnView(t.getType().name(), t.getAmount(), t.getBalanceAfter(), t.getReference(), t.getCreatedAt());
        }
    }

    // ---------- reports ----------
    public record ReportView(long ordersToday, BigDecimal revenueToday, long activeOrders,
                             List<TopItem> topItems, List<SlotLoad> slotLoad) {}

    public record TopItem(String name, long quantity, BigDecimal revenue) {}

    public record SlotLoad(String label, int booked, int capacity) {}
}
