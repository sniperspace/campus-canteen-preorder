package com.campus.canteen.repo;

import com.campus.canteen.domain.MenuItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface MenuItemRepository extends JpaRepository<MenuItem, Long> {

    List<MenuItem> findByAvailableTrueOrderByCategoryDisplayOrderAscNameAsc();

    @Modifying
    @Query("update MenuItem m set m.stockCount = m.stockCount - :qty where m.id = :id and m.available = true and m.stockCount >= :qty")
    int reserveStock(@Param("id") Long id, @Param("qty") int qty);

    @Modifying
    @Query("update MenuItem m set m.stockCount = m.stockCount + :qty where m.id = :id")
    int restoreStock(@Param("id") Long id, @Param("qty") int qty);
}
