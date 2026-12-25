package com.google.android.apps.wellbeing;

import android.annotation.SuppressLint;
import android.app.AutomaticZenRule;
import android.app.NotificationManager;
import android.content.Context;
import android.net.Uri;
import android.os.Looper;
import android.service.notification.Condition;
import java.util.Map;

/**
 * Command run as root through app_process, see {@link AndroidModes}. For uid 0, NotificationManager also
 * returns and switches modes owned by Android. Does two things only:
 *
 * list: prints "mode ID NAME ENABLED ACTIVE CONDITION" for each of Android's schedule modes, texts URI-encoded
 * set ID true|false: turns one of them on or off
 */
final class RootModes {
    static final String LINE_PREFIX = "mode ";

    private RootModes() {}

    public static void main(String[] args) {
        int code = 0;
        try {
            NotificationManager nm = systemContext().getSystemService(NotificationManager.class);
            if (args[0].equals("set")) {
                set(nm, args[1], Boolean.parseBoolean(args[2]));
            } else {
                list(nm);
            }
        } catch (Throwable e) {
            e.printStackTrace();
            code = 1;
        }
        System.out.flush();
        // The system context leaves threads running.
        System.exit(code);
    }

    private static void list(NotificationManager nm) {
        for (Map.Entry<String, AutomaticZenRule> e : nm.getAutomaticZenRules().entrySet()) {
            AutomaticZenRule rule = e.getValue();
            if (isAndroidSchedule(rule)) {
                System.out.println(LINE_PREFIX + Uri.encode(e.getKey()) + " " + Uri.encode(rule.getName())
                        + " " + rule.isEnabled()
                        + " " + (nm.getAutomaticZenRuleState(e.getKey()) == Condition.STATE_TRUE)
                        + " " + Uri.encode(rule.getConditionId().toString()));
            }
        }
    }

    /** The same call Settings makes for its on/off button. */
    private static void set(NotificationManager nm, String id, boolean active) {
        AutomaticZenRule rule = nm.getAutomaticZenRule(id);
        if (rule == null || !isAndroidSchedule(rule)) {
            throw new IllegalArgumentException("Not an Android schedule mode: " + id);
        }
        nm.setAutomaticZenRuleState(id, new Condition(rule.getConditionId(), "",
                active ? Condition.STATE_TRUE : Condition.STATE_FALSE, Condition.SOURCE_USER_ACTION));
    }

    private static boolean isAndroidSchedule(AutomaticZenRule rule) {
        Uri condition = rule.getConditionId();
        return rule.getOwner() != null && "android".equals(rule.getOwner().getPackageName())
                && "android".equals(condition.getAuthority()) && "/schedule".equals(condition.getPath());
    }

    @SuppressLint("PrivateApi")
    private static Context systemContext() throws ReflectiveOperationException {
        Looper.prepareMainLooper();
        Class<?> activityThread = Class.forName("android.app.ActivityThread");
        Object thread = activityThread.getMethod("systemMain").invoke(null);
        return (Context) activityThread.getMethod("getSystemContext").invoke(thread);
    }
}
