package com.google.android.apps.wellbeing;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.service.notification.Condition;
import java.time.ZonedDateTime;

/** Schedule alarms, mode and Do Not Disturb changes, boot, clock and time zone changes, app updates. */
public final class ScheduleReceiver extends BroadcastReceiver {
    /** Android switches its own mode at the scheduled minute; look shortly after. */
    private static final long ANDROID_MODE_DELAY_MS = 5000;

    @Override
    public void onReceive(Context context, Intent intent) {
        PendingResult result = goAsync();
        AndroidModes.EXECUTOR.execute(() -> {
            sync(context, false);
            result.finish();
        });
    }

    /**
     * Brings everything in line with the current source of Bedtime and arms an alarm for its next start or end.
     * See {@link AndroidModes} for the threads this may run on.
     *
     * @param edited the in-app schedule was just changed or selected by the user
     */
    static void sync(Context context, boolean edited) {
        ZonedDateTime now = ZonedDateTime.now();
        AndroidModes.Mode picked = AndroidModes.picked(context);
        Schedule schedule;
        if (picked != null) {
            schedule = picked.schedule;
            Bedtime.removeRule(context);
            // If the in-app schedule takes over again within the same window, its start has to be applied anew.
            state(context).edit().remove("applied").commit();
        } else {
            schedule = Schedule.load(context);
            applyPrevious(context, schedule, now, edited);
        }

        AlarmManager alarms = context.getSystemService(AlarmManager.class);
        PendingIntent alarm = PendingIntent.getBroadcast(context, 0,
                new Intent(context, ScheduleReceiver.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Schedule.Transition next = schedule.next(now);
        if (next == null) {
            alarms.cancel(alarm);
        } else {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,
                    next.millis + (picked != null ? ANDROID_MODE_DELAY_MS : 0), alarm);
        }
        ModeChangeJob.update(context);
        Bedtime.notifyWatch(context);
    }

    /**
     * Applies the latest in-app schedule start or end unless it was already applied, so a transition missed
     * while the phone was off still happens, and a manual change inside a window is left alone until
     * the next transition. After an edit, an end that already passed must not turn off a Bedtime that was
     * switched on by hand.
     */
    private static void applyPrevious(Context context, Schedule schedule, ZonedDateTime now, boolean edited) {
        SharedPreferences state = state(context);
        Schedule.Transition previous = schedule.previous(now);
        if (previous != null && state.getLong("applied", 0) != previous.millis) {
            if (previous.start || !edited) {
                Bedtime.apply(context, previous.start, Condition.SOURCE_SCHEDULE);
            }
            state.edit().putLong("applied", previous.millis).commit();
        }
    }

    private static SharedPreferences state(Context context) {
        return context.getSharedPreferences("scheduler", Context.MODE_PRIVATE);
    }
}
