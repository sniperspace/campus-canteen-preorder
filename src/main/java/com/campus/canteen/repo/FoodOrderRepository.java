package com.campus.canteen.repo;

import com.campus.canteen.domain.FoodOrder;
import com.campus.canteen.domain.OrderStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface FoodOrderRepository extends JpaRepository<FoodOrder, Long> {

    List<FoodOrder> findByUserIdOrderByCreatedAtDesc(Long userId);

    List<FoodOrder> findByStatusInOrderByCreatedAtAsc(Collection<OrderStatus> statuses);

    List<FoodOrder> findByCreatedAtBetweenOrderByCreatedAtDesc(Instant from, Instant to);

    Optional<FoodOrder> findByUserIdAndIdempotencyKey(Long userId, String key);

    @Query("select count(o) from FoodOrder o where o.status <> com.campus.canteen.domain.OrderStatus.CANCELLED")
    long countActive();

    @Query("select coalesce(sum(o.totalAmount),0) from FoodOrder o where o.status <> com.campus.canteen.domain.OrderStatus.CANCELLED and o.createdAt between :from and :to")
    java.math.BigDecimal revenueBetween(@Param("from") Instant from, @Param("to") Instant to);

    @Query("select count(o) from FoodOrder o where o.status <> com.campus.canteen.domain.OrderStatus.CANCELLED and o.createdAt between :from and :to")
    long countBetween(@Param("from") Instant from, @Param("to") Instant to);
}
