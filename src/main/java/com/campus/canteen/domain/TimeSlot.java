package com.campus.canteen.domain;

import jakarta.persistence.*;
import java.time.LocalTime;

@Entity
@Table(name = "time_slot", uniqueConstraints = @UniqueConstraint(columnNames = "label"))
public class TimeSlot {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 30)
    private String label;

    @Column(nullable = false)
    private LocalTime startTime;

    @Column(nullable = false)
    private LocalTime endTime;

    @Column(nullable = false)
    private int capacity;

    @Column(nullable = false)
    private int bookedCount = 0;

    public TimeSlot() {}

    public TimeSlot(String label, LocalTime startTime, LocalTime endTime, int capacity) {
        this.label = label;
        this.startTime = startTime;
        this.endTime = endTime;
        this.capacity = capacity;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getLabel() { return label; }
    public void setLabel(String l) { this.label = l; }
    public LocalTime getStartTime() { return startTime; }
    public void setStartTime(LocalTime t) { this.startTime = t; }
    public LocalTime getEndTime() { return endTime; }
    public void setEndTime(LocalTime t) { this.endTime = t; }
    public int getCapacity() { return capacity; }
    public void setCapacity(int c) { this.capacity = c; }
    public int getBookedCount() { return bookedCount; }
    public void setBookedCount(int b) { this.bookedCount = b; }
}
