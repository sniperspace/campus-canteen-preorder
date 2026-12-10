package com.campus.canteen.service;

import com.campus.canteen.domain.TimeSlot;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Slots repeat every day. A booking targets the NEXT occurrence of that slot,
 * which keeps the app usable whether it is 9 AM or 11 PM.
 */
public final class SlotClock {

    private SlotClock() {}

    public static LocalDateTime nextStart(TimeSlot slot) {
        LocalDateTime todayStart = LocalDate.now().atTime(slot.getStartTime());
        return todayStart.isAfter(LocalDateTime.now()) ? todayStart : todayStart.plusDays(1);
    }

    public static boolean isBookable(TimeSlot slot, long cutoffMinutes) {
        if (slot.getBookedCount() >= slot.getCapacity()) return false;
        return LocalDateTime.now().isBefore(nextStart(slot).minusMinutes(cutoffMinutes));
    }
}
