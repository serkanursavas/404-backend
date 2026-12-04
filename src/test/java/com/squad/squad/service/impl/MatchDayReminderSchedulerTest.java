package com.squad.squad.service.impl;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class MatchDayReminderSchedulerTest {

    private static LocalDateTime at(int day, int h, int m) {
        return LocalDateTime.of(2026, 12, day, h, m);
    }

    @Test
    void fiveHoursBefore() {
        assertEquals(at(4, 17, 0), MatchDayReminderScheduler.dueTime(at(4, 22, 0)));
        assertEquals(at(4, 19, 30), MatchDayReminderScheduler.dueTime(at(5, 0, 30))); // gece yarısından sonra: önceki akşam
    }

    @Test
    void earlyMatchShiftsToEightOrSkips() {
        assertEquals(at(6, 8, 0), MatchDayReminderScheduler.dueTime(at(6, 11, 0)));
        assertNull(MatchDayReminderScheduler.dueTime(at(6, 8, 30)));
        assertEquals(at(5, 22, 0), MatchDayReminderScheduler.dueTime(at(6, 3, 0))); // gece maçı: önceki akşam
        assertNull(MatchDayReminderScheduler.dueTime(at(6, 5, 0)));
    }
}
