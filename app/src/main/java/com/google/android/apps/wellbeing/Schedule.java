package com.google.android.apps.wellbeing;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.ByteArrayOutputStream;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.Arrays;

/**
 * Bedtime schedule: Bedtime starts at {@link #startMinute} on each selected day and ends at
 * {@link #endMinute}, on the next day when the end is not after the start.
 */
final class Schedule {
    private static final String PREFS = "schedule";
    private static final int ALL_DAYS = 0x7f;

    /** WindDownSchedule trigger, as Digital Wellbeing reports it (mhb: UNKNOWN, NONE, AUTOMATIC, CHARGING). */
    private static final int TRIGGER_NONE = 1;
    private static final int TRIGGER_AUTOMATIC = 2;
    /** Wind Down schedule error: the caller has no access. */
    private static final int ERROR_NO_ACCESS = 1;

    final boolean enabled;
    final int startMinute;
    final int endMinute;
    /** Bit (DayOfWeek.getValue() - 1) set for each day a Bedtime window starts on. */
    private final int days;

    private Schedule(boolean enabled, int startMinute, int endMinute, int days) {
        this.enabled = enabled;
        this.startMinute = startMinute;
        this.endMinute = endMinute;
        this.days = days;
    }

    static Schedule load(Context context) {
        SharedPreferences p = prefs(context);
        return new Schedule(p.getBoolean("enabled", false), p.getInt("start", 22 * 60 + 30),
                p.getInt("end", 7 * 60), p.getInt("days", ALL_DAYS));
    }

    /**
     * The schedule of an Android mode, as written in its condition id. Returns null when it doesn't parse.
     *
     * @param days e.g. "1.2.3", where 1 is Sunday
     * @param start hour and minute, e.g. "3.0" or "11.30"; same for end
     */
    static Schedule fromAndroid(String days, String start, String end, boolean enabled) {
        try {
            int dayBits = 0;
            for (String day : days.isEmpty() ? new String[0] : days.split("\\.")) {
                int isoDay = (Integer.parseInt(day) + 5) % 7 + 1;
                dayBits |= 1 << (isoDay - 1);
            }
            return new Schedule(enabled, minute(start), minute(end), dayBits);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static int minute(String hourDotMinute) {
        String[] parts = hourDotMinute.split("\\.");
        return LocalTime.of(Integer.parseInt(parts[0]), Integer.parseInt(parts[1])).toSecondOfDay() / 60;
    }

    void save(Context context) {
        prefs(context).edit().putBoolean("enabled", enabled).putInt("start", startMinute)
                .putInt("end", endMinute).putInt("days", days).commit();
    }

    Schedule withEnabled(boolean value) {
        return new Schedule(value, startMinute, endMinute, days);
    }

    Schedule withStart(int minute) {
        return new Schedule(enabled, minute, endMinute, days);
    }

    Schedule withEnd(int minute) {
        return new Schedule(enabled, startMinute, minute, days);
    }

    Schedule withDay(DayOfWeek day, boolean on) {
        int bit = 1 << (day.getValue() - 1);
        return new Schedule(enabled, startMinute, endMinute, on ? days | bit : days & ~bit);
    }

    boolean hasDay(DayOfWeek day) {
        return (days & (1 << (day.getValue() - 1))) != 0;
    }

    /** An equal start and end would make an empty window, so such a schedule never runs. */
    boolean runs() {
        return enabled && days != 0 && startMinute != endMinute;
    }

    static final class Transition {
        final long millis;
        final boolean start;

        Transition(long millis, boolean start) {
            this.millis = millis;
            this.start = start;
        }
    }

    /** The latest start or end at or before now, or null if the schedule doesn't run. */
    Transition previous(ZonedDateTime now) {
        long nowMillis = now.toInstant().toEpochMilli();
        Transition best = null;
        for (Transition t : transitionsAround(now)) {
            if (t.millis <= nowMillis && (best == null || t.millis > best.millis)) {
                best = t;
            }
        }
        return best;
    }

    /** The first start or end after now, or null if the schedule doesn't run. */
    Transition next(ZonedDateTime now) {
        long nowMillis = now.toInstant().toEpochMilli();
        Transition best = null;
        for (Transition t : transitionsAround(now)) {
            if (t.millis > nowMillis && (best == null || t.millis < best.millis)) {
                best = t;
            }
        }
        return best;
    }

    /** Windows starting from 8 days before to 8 days after now; one selected day guarantees one before and after. */
    private Transition[] transitionsAround(ZonedDateTime now) {
        if (!runs()) {
            return new Transition[0];
        }
        Transition[] out = new Transition[17 * 2];
        int n = 0;
        LocalDate today = now.toLocalDate();
        LocalTime start = LocalTime.of(startMinute / 60, startMinute % 60);
        LocalTime end = LocalTime.of(endMinute / 60, endMinute % 60);
        for (int i = -8; i <= 8; i++) {
            LocalDate day = today.plusDays(i);
            if (!hasDay(day.getDayOfWeek())) {
                continue;
            }
            LocalDate endDay = endMinute > startMinute ? day : day.plusDays(1);
            out[n++] = new Transition(ZonedDateTime.of(day, start, now.getZone()).toInstant().toEpochMilli(), true);
            out[n++] = new Transition(ZonedDateTime.of(endDay, end, now.getZone()).toInstant().toEpochMilli(), false);
        }
        return Arrays.copyOf(out, n);
    }

    /**
     * Serialized WindDownScheduleResult (the Pixel Watch app's qhn):
     * oneof { WindDownSchedule schedule = 1; Error error = 2; } Trigger trigger = 3;
     * WindDownSchedule: google.type.TimeOfDay start = 1, end = 2; repeated google.type.DayOfWeek days = 3.
     */
    byte[] toProto() {
        ByteArrayOutputStream schedule = new ByteArrayOutputStream();
        writeMessage(schedule, 1, timeOfDay(startMinute));
        writeMessage(schedule, 2, timeOfDay(endMinute));
        for (DayOfWeek day : DayOfWeek.values()) {
            if (hasDay(day)) {
                writeVarintField(schedule, 3, day.getValue());
            }
        }
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        writeMessage(result, 1, schedule.toByteArray());
        writeVarintField(result, 3, enabled ? TRIGGER_AUTOMATIC : TRIGGER_NONE);
        return result.toByteArray();
    }

    static byte[] noAccessProto() {
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        writeVarintField(result, 2, ERROR_NO_ACCESS);
        return result.toByteArray();
    }

    private static byte[] timeOfDay(int minute) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeVarintField(out, 1, minute / 60);
        writeVarintField(out, 2, minute % 60);
        return out.toByteArray();
    }

    private static void writeMessage(ByteArrayOutputStream out, int field, byte[] message) {
        writeVarint(out, field << 3 | 2);
        writeVarint(out, message.length);
        out.write(message, 0, message.length);
    }

    private static void writeVarintField(ByteArrayOutputStream out, int field, int value) {
        writeVarint(out, field << 3);
        writeVarint(out, value);
    }

    private static void writeVarint(ByteArrayOutputStream out, int value) {
        while ((value & ~0x7f) != 0) {
            out.write(value & 0x7f | 0x80);
            value >>>= 7;
        }
        out.write(value);
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
