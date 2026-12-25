package com.google.android.apps.wellbeing;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import org.junit.Test;

public class ScheduleTest {
    private static final ZoneId ZONE = ZoneId.of("America/New_York");
    private static final String EVERY_DAY = "1.2.3.4.5.6.7";

    @Test
    public void overnightWindowEndsTheNextDay() {
        Schedule fridays = schedule("6", "22.30", "7.0");
        ZonedDateTime saturdayNight = at("2026-12-26T01:00");

        assertTransition(fridays.previous(saturdayNight), "2026-12-25T22:30", true);
        assertTransition(fridays.next(saturdayNight), "2026-12-26T07:00", false);
    }

    @Test
    public void singleDayRepeatsWeekly() {
        Schedule fridays = schedule("6", "3.0", "11.30");
        ZonedDateTime afterTheEnd = at("2026-12-25T11:30");

        assertTransition(fridays.previous(afterTheEnd), "2026-12-25T11:30", false);
        assertTransition(fridays.next(afterTheEnd), "2027-01-01T03:00", true);
    }

    @Test
    public void startCountsFromItsExactMinute() {
        Schedule daily = schedule(EVERY_DAY, "22.30", "7.0");

        assertTransition(daily.previous(at("2026-12-25T22:30")), "2026-12-25T22:30", true);
        assertTransition(daily.next(at("2026-12-25T22:30")), "2026-12-26T07:00", false);
    }

    @Test
    public void startSkippedByDaylightSavingMovesAnHourLater() {
        Schedule daily = schedule(EVERY_DAY, "2.30", "9.0");

        assertTransition(daily.next(at("2027-03-14T00:00")), "2027-03-14T03:30", true);
    }

    @Test
    public void scheduleThatCannotRunHasNoTransitions() {
        ZonedDateTime now = at("2026-12-25T12:00");
        Schedule[] idle = {
                Schedule.fromAndroid(EVERY_DAY, "22.30", "7.0", false),
                schedule("", "22.30", "7.0"),
                schedule(EVERY_DAY, "7.0", "7.0"),
        };

        for (Schedule s : idle) {
            assertNull(s.previous(now));
            assertNull(s.next(now));
        }
    }

    @Test
    public void androidDaysStartOnSunday() {
        Schedule weekend = schedule("1.7", "3.0", "11.30");

        assertTrue(weekend.hasDay(DayOfWeek.SUNDAY));
        assertTrue(weekend.hasDay(DayOfWeek.SATURDAY));
        assertFalse(weekend.hasDay(DayOfWeek.MONDAY));
        assertFalse(weekend.hasDay(DayOfWeek.FRIDAY));
    }

    @Test
    public void unknownAndroidFormatIsRejected() {
        assertNull(schedule(null, "3.0", "11.30"));
        assertNull(schedule("1", "3", "11.30"));
        assertNull(schedule("1", "3.0", "24.0"));
        assertNull(schedule("x", "3.0", "11.30"));
    }

    /** These exact bytes were accepted by the Pixel Watch app. */
    @Test
    public void protoIsWhatThePixelWatchAppReads() {
        assertArrayEquals(new byte[] {
                10, 26, 10, 4, 8, 3, 16, 0, 18, 4, 8, 11, 16, 30,
                24, 1, 24, 2, 24, 3, 24, 4, 24, 5, 24, 6, 24, 7, 24, 2,
        }, schedule(EVERY_DAY, "3.0", "11.30").toProto());
    }

    private static Schedule schedule(String days, String start, String end) {
        return Schedule.fromAndroid(days, start, end, true);
    }

    private static ZonedDateTime at(String local) {
        return ZonedDateTime.of(LocalDateTime.parse(local), ZONE);
    }

    private static void assertTransition(Schedule.Transition actual, String local, boolean start) {
        assertEquals(at(local), Instant.ofEpochMilli(actual.millis).atZone(ZONE));
        assertEquals(start, actual.start);
    }
}
