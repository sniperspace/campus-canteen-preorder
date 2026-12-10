package com.campus.canteen;

import com.campus.canteen.domain.*;
import com.campus.canteen.repo.*;
import com.campus.canteen.security.ApiException;
import com.campus.canteen.service.OrderService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import jakarta.persistence.EntityManager;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.*;

/**
 * These tests encode the five business rules. If one of them ever goes red,
 * the app has stopped being a pre-ordering system and become a CRUD demo.
 */
@SpringBootTest
@Transactional
class OrderServiceTest {

    @Autowired OrderService orderService;
    @Autowired UserRepository users;
    @Autowired MenuItemRepository menu;
    @Autowired CategoryRepository categories;
    @Autowired TimeSlotRepository slots;
    @Autowired FoodOrderRepository orders;
    @Autowired EntityManager em;

    AppUser student;
    MenuItem thali;
    TimeSlot lunch;

    @BeforeEach
    void setUp() {
        student = new AppUser();
        student.setName("Test Student");
        student.setEmail("test" + System.nanoTime() + "@campus.edu");
        student.setPasswordHash("x");
        student.setRole(Role.STUDENT);
        student.setWalletBalance(new BigDecimal("500.00"));
        student = users.save(student);

        Category c = categories.save(new Category("Test " + System.nanoTime(), 9));
        MenuItem item = new MenuItem("Test Thali", "test", new BigDecimal("100.00"), true, 5);
        item.setCategory(c);
        thali = menu.save(item);

        lunch = slots.save(new TimeSlot("Test " + System.nanoTime(), LocalTime.of(23, 58), LocalTime.of(23, 59), 2));
    }

    @Test
    void placesOrderAndDebitsWallet() {
        FoodOrder order = orderService.placeOrder(student.getId(), lunch.getId(),
                List.of(new OrderService.CartLine(thali.getId(), 2)), PaymentMethod.WALLET, null, null);

        assertThat(order.getTotalAmount()).isEqualByComparingTo("200.00");
        assertThat(order.getPickupCode()).hasSize(4);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PLACED);
        assertThat(users.findById(student.getId()).orElseThrow().getWalletBalance())
                .isEqualByComparingTo("300.00");
        // bulk stock update bypasses the persistence context, so read it fresh
        em.flush();
        em.clear();
        assertThat(menu.findById(thali.getId()).orElseThrow().getStockCount()).isEqualTo(3);
    }

    @Test
    void rejectsWhenStockIsInsufficient_andLeavesNoOrder() {
        long before = orders.count();

        assertThatThrownBy(() -> orderService.placeOrder(student.getId(), lunch.getId(),
                List.of(new OrderService.CartLine(thali.getId(), 9)), PaymentMethod.WALLET, null, null))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("left");

        assertThat(orders.count()).isEqualTo(before);
        em.flush();
        em.clear();
        assertThat(menu.findById(thali.getId()).orElseThrow().getStockCount()).isEqualTo(5);
        // wallet untouched
        assertThat(users.findById(student.getId()).orElseThrow().getWalletBalance())
                .isEqualByComparingTo("500.00");
    }

    @Test
    void rejectsWhenSlotIsFull() {
        // capacity is 2 in setUp
        orderService.placeOrder(student.getId(), lunch.getId(),
                List.of(new OrderService.CartLine(thali.getId(), 1)), PaymentMethod.CASH, null, null);
        orderService.placeOrder(student.getId(), lunch.getId(),
                List.of(new OrderService.CartLine(thali.getId(), 1)), PaymentMethod.CASH, null, null);

        assertThatThrownBy(() -> orderService.placeOrder(student.getId(), lunch.getId(),
                List.of(new OrderService.CartLine(thali.getId(), 1)), PaymentMethod.CASH, null, null))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("full");
    }

    @Test
    void sameIdempotencyKeyReturnsTheSameOrder() {
        String key = "key-" + System.nanoTime();
        FoodOrder first = orderService.placeOrder(student.getId(), lunch.getId(),
                List.of(new OrderService.CartLine(thali.getId(), 1)), PaymentMethod.WALLET, null, key);
        FoodOrder second = orderService.placeOrder(student.getId(), lunch.getId(),
                List.of(new OrderService.CartLine(thali.getId(), 1)), PaymentMethod.WALLET, null, key);

        assertThat(second.getId()).isEqualTo(first.getId());
        // charged only once
        assertThat(users.findById(student.getId()).orElseThrow().getWalletBalance())
                .isEqualByComparingTo("400.00");
    }

    @Test
    void rejectsOtherStudentsOrder() {
        FoodOrder order = orderService.placeOrder(student.getId(), lunch.getId(),
                List.of(new OrderService.CartLine(thali.getId(), 1)), PaymentMethod.WALLET, null, null);

        assertThatThrownBy(() -> orderService.cancel(999_999L, order.getId(), false))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("another student");
    }

    @Test
    void cancelRestoresStockAndRefundsWalletOnce() {
        FoodOrder order = orderService.placeOrder(student.getId(), lunch.getId(),
                List.of(new OrderService.CartLine(thali.getId(), 2)), PaymentMethod.WALLET, null, null);

        orderService.cancel(student.getId(), order.getId(), false);

        em.flush();
        em.clear();
        MenuItem after = menu.findById(thali.getId()).orElseThrow();
        assertThat(after.getStockCount()).isEqualTo(5);
        assertThat(users.findById(student.getId()).orElseThrow().getWalletBalance())
                .isEqualByComparingTo("500.00");

        // second cancel must not refund twice
        assertThatThrownBy(() -> orderService.cancel(student.getId(), order.getId(), false))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("already cancelled");
    }

    @Test
    void illegalStatusJumpIsRejected() {
        FoodOrder order = orderService.placeOrder(student.getId(), lunch.getId(),
                List.of(new OrderService.CartLine(thali.getId(), 1)), PaymentMethod.CASH, null, null);

        assertThatThrownBy(() -> orderService.advance(order.getId(), OrderStatus.READY))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Cannot move");

        orderService.advance(order.getId(), OrderStatus.PREPARING);
        orderService.advance(order.getId(), OrderStatus.READY);
        assertThat(orders.findById(order.getId()).orElseThrow().getStatus()).isEqualTo(OrderStatus.READY);
    }

    @Test
    void walletChargeHappensAtTheDatabasePrice_notAClientSuppliedOne() {
        FoodOrder order = orderService.placeOrder(student.getId(), lunch.getId(),
                List.of(new OrderService.CartLine(thali.getId(), 1)), PaymentMethod.WALLET, null, null);

        // The price used is the one stored on the item at order time.
        assertThat(order.getItems().get(0).getUnitPriceSnapshot()).isEqualByComparingTo("100.00");
        assertThat(orders.findById(order.getId()).orElseThrow().getTotalAmount())
                .isEqualByComparingTo("100.00");
    }
}
