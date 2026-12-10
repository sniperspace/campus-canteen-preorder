package com.campus.canteen.service;

import com.campus.canteen.domain.*;
import com.campus.canteen.repo.*;
import com.campus.canteen.security.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class OrderService {

    public record CartLine(Long menuItemId, int quantity) {}

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private final FoodOrderRepository orders;
    private final MenuItemRepository menu;
    private final TimeSlotRepository slots;
    private final UserRepository users;
    private final WalletTxnRepository walletTxns;
    private final long cutoffMinutes;

    public OrderService(FoodOrderRepository orders, MenuItemRepository menu, TimeSlotRepository slots,
                        UserRepository users, WalletTxnRepository walletTxns,
                        @Value("${app.slot.cutoff-minutes:10}") long cutoffMinutes) {
        this.orders = orders;
        this.menu = menu;
        this.slots = slots;
        this.users = users;
        this.walletTxns = walletTxns;
        this.cutoffMinutes = cutoffMinutes;
    }

    /** Everything below runs in ONE transaction: if stock fails, the order must not exist. */
    @Transactional
    public FoodOrder placeOrder(Long userId, Long slotId, List<CartLine> lines, PaymentMethod method,
                                String notes, String idempotencyKey) {
        if (lines == null || lines.isEmpty())
            throw new ApiException(400, "EMPTY_CART", "Your cart is empty");
        if (lines.size() > 15)
            throw new ApiException(400, "TOO_MANY_LINES", "A single order can hold at most 15 different items");

        // ---- Rule 4: idempotency. Same key + same user => return the original order, never charge twice.
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            Optional<FoodOrder> existing = orders.findByUserIdAndIdempotencyKey(userId, idempotencyKey.trim());
            if (existing.isPresent()) return existing.get();
        }

        AppUser user = users.findById(userId)
                .orElseThrow(() -> new ApiException(401, "UNKNOWN_USER", "Please log in again"));

        TimeSlot slot = slots.findById(slotId)
                .orElseThrow(() -> new ApiException(404, "SLOT_NOT_FOUND", "That pickup slot does not exist"));
        assertSlotOpen(slot);

        // ---- Rule 3: prices come from the database, never from the request body.
        Map<Long, Integer> mergedQty = new LinkedHashMap<>();
        for (CartLine line : lines) {
            if (line.quantity() <= 0 || line.quantity() > 10)
                throw new ApiException(400, "BAD_QUANTITY", "Quantity per item must be between 1 and 10");
            mergedQty.merge(line.menuItemId(), line.quantity(), Integer::sum);
        }

        FoodOrder order = new FoodOrder();
        order.setUser(user);
        order.setSlot(slot);
        order.setStatus(OrderStatus.PLACED);
        order.setPaymentMethod(method == null ? PaymentMethod.WALLET : method);
        order.setNotes(trimTo(notes, 200));
        order.setIdempotencyKey(idempotencyKey == null || idempotencyKey.isBlank() ? null : idempotencyKey.trim());
        order.setPickupCode(newPickupCode());

        BigDecimal total = BigDecimal.ZERO;
        for (Map.Entry<Long, Integer> entry : mergedQty.entrySet()) {
            MenuItem item = menu.findById(entry.getKey())
                    .orElseThrow(() -> new ApiException(404, "ITEM_NOT_FOUND", "An item in your cart no longer exists"));
            if (!item.isAvailable())
                throw new ApiException(409, "ITEM_UNAVAILABLE", item.getName() + " is not available right now");

            // ---- Rule 2: atomic conditional decrement. 0 rows updated => not enough stock.
            int reserved = menu.reserveStock(item.getId(), entry.getValue());
            if (reserved == 0)
                throw new ApiException(409, "OUT_OF_STOCK",
                        "Only " + item.getStockCount() + " x " + item.getName() + " left, please reduce the quantity");

            BigDecimal lineTotal = item.getPrice().multiply(BigDecimal.valueOf(entry.getValue()));
            OrderItem line = new OrderItem();
            line.setMenuItemId(item.getId());
            line.setNameSnapshot(item.getName());
            line.setUnitPriceSnapshot(item.getPrice());
            line.setQuantity(entry.getValue());
            line.setLineTotal(lineTotal);
            order.addItem(line);
            total = total.add(lineTotal);
        }
        order.setTotalAmount(total);

        // ---- Rule 1: slot capacity, also via a conditional update.
        if (slots.book(slot.getId()) == 0)
            throw new ApiException(409, "SLOT_FULL", "Slot " + slot.getLabel() + " is full, please pick another one");

        if (order.getPaymentMethod() == PaymentMethod.WALLET) {
            if (user.getWalletBalance().compareTo(total) < 0)
                throw new ApiException(409, "INSUFFICIENT_BALANCE",
                        "Wallet balance is Rs " + user.getWalletBalance() + ", order total is Rs " + total);
            debitWallet(user, total, "Order payment");
        }

        return orders.save(order);
    }

    /** Students cancel before the kitchen starts; money and stock both come back exactly once. */
    @Transactional
    public FoodOrder cancel(Long userId, Long orderId, boolean isStaff) {
        FoodOrder order = orders.findById(orderId)
                .orElseThrow(() -> new ApiException(404, "ORDER_NOT_FOUND", "Order not found"));

        // ---- Rule 5: ownership check.
        if (!isStaff && !order.getUser().getId().equals(userId))
            throw new ApiException(403, "NOT_YOUR_ORDER", "This order belongs to another student");

        if (order.getStatus() == OrderStatus.CANCELLED)
            throw new ApiException(409, "ALREADY_CANCELLED", "This order is already cancelled");
        if (order.getStatus() == OrderStatus.COMPLETED)
            throw new ApiException(409, "ALREADY_COMPLETED", "A collected order cannot be cancelled");
        if (order.getStatus() == OrderStatus.READY)
            throw new ApiException(409, "ALREADY_READY", "Your food is ready at the counter, it cannot be cancelled");

        assertBeforeSlotStart(order.getSlot());

        order.setStatus(OrderStatus.CANCELLED);
        for (OrderItem line : order.getItems()) {
            menu.restoreStock(line.getMenuItemId(), line.getQuantity());
        }
        slots.release(order.getSlot().getId());
        if (order.getPaymentMethod() == PaymentMethod.WALLET) {
            creditWallet(order.getUser(), order.getTotalAmount(), "Refund for order #" + order.getId());
        }
        return orders.save(order);
    }

    @Transactional
    public FoodOrder advance(Long orderId, OrderStatus next) {
        FoodOrder order = orders.findById(orderId)
                .orElseThrow(() -> new ApiException(404, "ORDER_NOT_FOUND", "Order not found"));

        // The transition table: only these moves are legal.
        Map<OrderStatus, List<OrderStatus>> allowed = Map.of(
                OrderStatus.PLACED, List.of(OrderStatus.PREPARING),
                OrderStatus.PREPARING, List.of(OrderStatus.READY),
                OrderStatus.READY, List.of(OrderStatus.COMPLETED)
        );
        List<OrderStatus> nexts = allowed.getOrDefault(order.getStatus(), List.of());
        if (!nexts.contains(next))
            throw new ApiException(409, "BAD_TRANSITION",
                    "Cannot move order from " + order.getStatus() + " to " + next);

        order.setStatus(next);
        if (next == OrderStatus.READY) order.setReadyAt(Instant.now());
        return orders.save(order);
    }

    private void assertSlotOpen(TimeSlot slot) {
        if (slot.getBookedCount() >= slot.getCapacity())
            throw new ApiException(409, "SLOT_FULL", "Slot " + slot.getLabel() + " is full, please pick another one");
        if (!SlotClock.isBookable(slot, cutoffMinutes))
            throw new ApiException(409, "SLOT_CLOSED",
                    "Slot " + slot.getLabel() + " is closed for booking (cutoff " + cutoffMinutes + " min before start)");
    }

    private void assertBeforeSlotStart(TimeSlot slot) {
        if (LocalDateTime.now().isAfter(SlotClock.nextStart(slot).minusMinutes(cutoffMinutes)))
            throw new ApiException(409, "CANCEL_WINDOW_CLOSED",
                    "Cancellation closed " + cutoffMinutes + " minutes before the pickup slot");
    }

    private void debitWallet(AppUser user, BigDecimal amount, String ref) {
        user.setWalletBalance(user.getWalletBalance().subtract(amount));
        users.save(user);
        WalletTxn txn = new WalletTxn();
        txn.setUser(user);
        txn.setType(WalletTxn.Type.DEBIT);
        txn.setAmount(amount);
        txn.setBalanceAfter(user.getWalletBalance());
        txn.setReference(ref);
        walletTxns.save(txn);
    }

    private void creditWallet(AppUser user, BigDecimal amount, String ref) {
        user.setWalletBalance(user.getWalletBalance().add(amount));
        users.save(user);
        WalletTxn txn = new WalletTxn();
        txn.setUser(user);
        txn.setType(WalletTxn.Type.REFUND);
        txn.setAmount(amount);
        txn.setBalanceAfter(user.getWalletBalance());
        txn.setReference(ref);
        walletTxns.save(txn);
    }

    private static String newPickupCode() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 4; i++) sb.append(CODE_CHARS.charAt(RANDOM.nextInt(CODE_CHARS.length())));
        return sb.toString();
    }

    private static String trimTo(String value, int max) {
        if (value == null) return null;
        String v = value.trim();
        return v.length() <= max ? v : v.substring(0, max);
    }
}
