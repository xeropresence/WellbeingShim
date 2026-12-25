package com.google.android.apps.wellbeing;

import android.app.AutomaticZenRule;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.service.notification.Condition;
import android.util.Base64;
import java.util.Map;

/**
 * Bedtime as the Pixel Watch app sees it: the picked Android mode (see {@link AndroidModes}), or else a mode
 * owned by this app. Android reserves TYPE_BEDTIME for the package named in config_systemWellbeing, which
 * GrapheneOS leaves empty, so the app's own mode is TYPE_OTHER.
 */
final class Bedtime {
    static final String WATCH_PACKAGE = "com.google.android.apps.wear.companion";

    /** Wind Down API states, as the Pixel Watch app decodes them. */
    static final int STATE_UNAVAILABLE = -1;
    static final int STATE_OFF = 0;
    static final int STATE_ON = 1;

    private static final String ACTION_STATE_CHANGED =
            "com.google.android.apps.wellbeing.action.ACTION_WIND_DOWN_STATE_CHANGED";
    private static final String ACTION_SCHEDULE_CHANGED =
            "com.google.android.apps.wellbeing.action.ACTION_WIND_DOWN_SCHEDULE_CHANGED";
    private static final Uri CONDITION_ID =
            Uri.parse("condition://com.google.android.apps.wellbeing/bedtime");

    private Bedtime() {}

    static boolean hasPolicyAccess(Context context) {
        return nm(context).isNotificationPolicyAccessGranted();
    }

    static int state(Context context) {
        AndroidModes.Mode picked = AndroidModes.picked(context);
        if (picked != null) {
            return picked.active ? STATE_ON : STATE_OFF;
        }
        NotificationManager nm = nm(context);
        if (!nm.isNotificationPolicyAccessGranted()) {
            return STATE_UNAVAILABLE;
        }
        String id = findRule(nm);
        return id != null && nm.getAutomaticZenRuleState(id) == Condition.STATE_TRUE ? STATE_ON : STATE_OFF;
    }

    static Schedule schedule(Context context) {
        AndroidModes.Mode picked = AndroidModes.picked(context);
        return picked != null ? picked.schedule : Schedule.load(context);
    }

    /** Turned on or off by the user, here or on the watch. Returns false when it couldn't be switched. */
    static boolean set(Context context, boolean on) {
        boolean done = AndroidModes.setPickedActive(context, on)
                // Still picked with root there, but it didn't answer: don't switch the app's own mode instead.
                || (AndroidModes.picked(context) == null && apply(context, on, Condition.SOURCE_USER_ACTION));
        if (done) {
            notifyWatch(context);
        }
        return done;
    }

    /**
     * Switches the app's own mode. Returns false when Do Not Disturb access is missing.
     *
     * @param source a Condition.SOURCE_* constant
     */
    static boolean apply(Context context, boolean on, int source) {
        NotificationManager nm = nm(context);
        if (!nm.isNotificationPolicyAccessGranted()) {
            return false;
        }
        String id = on ? ensureRule(context, nm) : findRule(nm);
        if (id != null) {
            nm.setAutomaticZenRuleState(id, new Condition(CONDITION_ID, on ? "On" : "Off",
                    on ? Condition.STATE_TRUE : Condition.STATE_FALSE, source));
        }
        return true;
    }

    /** Removes the app's own mode while an Android mode takes its place. Android restores the user's edits to it. */
    static void removeRule(Context context) {
        NotificationManager nm = nm(context);
        String id = nm.isNotificationPolicyAccessGranted() ? findRule(nm) : null;
        if (id != null) {
            nm.removeAutomaticZenRule(id);
        }
    }

    /** Tells the Pixel Watch app to re-query whatever changed since it was last told. It ignores the extras. */
    static synchronized void notifyWatch(Context context) {
        int state = state(context);
        String schedule = Base64.encodeToString(schedule(context).toProto(), Base64.NO_WRAP);
        SharedPreferences reported = context.getSharedPreferences("reported", Context.MODE_PRIVATE);
        boolean stateChanged = !reported.contains("state") || reported.getInt("state", 0) != state;
        boolean scheduleChanged = !schedule.equals(reported.getString("schedule", null));
        reported.edit().putInt("state", state).putString("schedule", schedule).commit();
        if (stateChanged) {
            send(context, ACTION_STATE_CHANGED);
        }
        if (scheduleChanged) {
            send(context, ACTION_SCHEDULE_CHANGED);
        }
    }

    private static void send(Context context, String action) {
        context.sendBroadcast(new Intent(action)
                .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES).setPackage(WATCH_PACKAGE));
    }

    private static String findRule(NotificationManager nm) {
        for (Map.Entry<String, AutomaticZenRule> e : nm.getAutomaticZenRules().entrySet()) {
            if (CONDITION_ID.equals(e.getValue().getConditionId())) {
                return e.getKey();
            }
        }
        return null;
    }

    private static String ensureRule(Context context, NotificationManager nm) {
        String id = findRule(nm);
        if (id != null) {
            return id;
        }
        AutomaticZenRule rule = new AutomaticZenRule.Builder("Bedtime", CONDITION_ID)
                .setType(AutomaticZenRule.TYPE_OTHER)
                .setConfigurationActivity(new ComponentName(context, MainActivity.class))
                .setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                .setManualInvocationAllowed(true)
                .setTriggerDescription("Synced with your watch")
                .build();
        return nm.addAutomaticZenRule(rule);
    }

    private static NotificationManager nm(Context context) {
        return context.getSystemService(NotificationManager.class);
    }
}
