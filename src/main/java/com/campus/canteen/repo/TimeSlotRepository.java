package com.campus.canteen.repo;

import com.campus.canteen.domain.TimeSlot;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface TimeSlotRepository extends JpaRepository<TimeSlot, Long> {
    List<TimeSlot> findAllByOrderByStartTimeAsc();
    Optional<TimeSlot> findByLabel(String label);

    @Modifying
    @Query("update TimeSlot t set t.bookedCount = t.bookedCount + 1 where t.id = :id and t.bookedCount < t.capacity")
    int book(@Param("id") Long id);

    @Modifying
    @Query("update TimeSlot t set t.bookedCount = t.bookedCount - 1 where t.id = :id and t.bookedCount > 0")
    int release(@Param("id") Long id);
}
