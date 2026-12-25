package com.google.android.apps.wellbeing;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.provider.Settings;
import android.util.Log;
import com.topjohnwu.superuser.NoShellException;
import com.topjohnwu.superuser.Shell;
import com.topjohnwu.superuser.ShellUtils;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Optional, needs root: one of Android's own schedule modes (Settings > Modes) picked to act as Bedtime.
 * Without root, or with nothing picked, the in-app schedule applies.
 *
 * Methods may run a root command and wait for it: call them on {@link #EXECUTOR} or a binder thread.
 */
final class AndroidModes {
    static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    private static final String TAG = "WellbeingShim";
    /** Settings.Global.ZEN_MODE_CONFIG_ETAG: changes whenever a mode is edited, turned on or turned off. */
    private static final String ETAG = "zen_mode_config_etag";
    private static final int TIMEOUT_SECONDS = 5;

    private AndroidModes() {}

    static final class Mode {
        final String id;
        final String name;
        final boolean active;
        /** Null when Android's condition has an unknown format. */
        final Schedule schedule;
        private final String condition;

        private Mode(String id, String name, boolean enabled, boolean active, String condition) {
            this.id = id;
            this.name = name;
            this.active = active;
            this.condition = condition;
            // condition://android/schedule?days=1.2.3&start=3.0&end=11.30&exitAtAlarm=true
            Uri uri = Uri.parse(condition);
            this.schedule = Schedule.fromAndroid(uri.getQueryParameter("days"), uri.getQueryParameter("start"),
                    uri.getQueryParameter("end"), enabled);
        }
    }

    static Uri changeUri() {
        return Settings.Global.getUriFor(ETAG);
    }

    static boolean isPicked(Context context) {
        return prefs(context).contains("id");
    }

    /** @param mode null for the in-app schedule */
    static synchronized void pick(Context context, Mode mode) {
        prefs(context).edit().clear().commit();
        if (mode != null) {
            save(context, mode, null);
        }
    }

    /** The picked mode, or null when the in-app schedule applies. Only runs a root command after a mode changed. */
    static synchronized Mode picked(Context context) {
        if (!isPicked(context)) {
            return null;
        }
        String etag = etag(context);
        if (etag == null || !etag.equals(prefs(context).getString("etag", null))) {
            // If root is there but the command fails, the last known state is the best guess.
            list(context);
        }
        SharedPreferences p = prefs(context);
        return p.contains("id") && !p.getBoolean("no_root", false)
                ? new Mode(p.getString("id", null), p.getString("name", ""), p.getBoolean("enabled", false),
                        p.getBoolean("active", false), p.getString("condition", ""))
                : null;
    }

    /** Android's schedule modes, or null without root. Also refreshes the saved copy of the picked one. */
    static synchronized List<Mode> list(Context context) {
        // Read first: a change in between leaves an outdated etag, so the next call reads the modes again.
        String etag = etag(context);
        List<String> lines = runAsRoot(context, "list");
        if (lines == null) {
            return null;
        }
        List<Mode> modes = new ArrayList<>();
        for (String line : lines) {
            if (!line.startsWith(RootModes.LINE_PREFIX)) {
                continue;
            }
            String[] f = line.split(" ", -1);
            Mode mode = new Mode(Uri.decode(f[1]), Uri.decode(f[2]), Boolean.parseBoolean(f[3]),
                    Boolean.parseBoolean(f[4]), Uri.decode(f[5]));
            if (mode.schedule != null) {
                modes.add(mode);
            }
        }
        refreshPicked(context, modes, etag);
        return modes;
    }

    /** Returns false when no mode is picked or root is missing. */
    static synchronized boolean setPickedActive(Context context, boolean active) {
        String id = prefs(context).getString("id", null);
        return id != null
                && runAsRoot(context, "set " + ShellUtils.escapedString(id) + " " + active) != null;
    }

    /**
     * Runs {@link RootModes} from this APK. Returns its output, or null without root or when it fails.
     * Opens a new shell each time: root granted or revoked in between counts, and no root shell stays around.
     */
    private static List<String> runAsRoot(Context context, String args) {
        List<String> out = new ArrayList<>();
        List<String> err = new ArrayList<>();
        try (Shell shell = Shell.Builder.create().setTimeout(TIMEOUT_SECONDS).build()) {
            if (!shell.isRoot()) {
                // Stop trusting the saved copy, so that the in-app schedule takes over now.
                prefs(context).edit().remove("etag").putBoolean("no_root", true).commit();
                return null;
            }
            Shell.Result result = shell.newJob()
                    .add("CLASSPATH=" + ShellUtils.escapedString(context.getPackageCodePath())
                            + " timeout " + TIMEOUT_SECONDS + " /system/bin/app_process /system/bin "
                            + RootModes.class.getName() + " " + args)
                    .to(out, err).exec();
            if (result.isSuccess()) {
                return out;
            }
            Log.w(TAG, "Root command failed with " + result.getCode() + ": " + String.join("\n", err));
        } catch (NoShellException | IOException e) {
            Log.w(TAG, "Root command failed", e);
        }
        return null;
    }

    private static void refreshPicked(Context context, List<Mode> modes, String etag) {
        String id = prefs(context).getString("id", null);
        if (id == null) {
            return;
        }
        for (Mode mode : modes) {
            if (mode.id.equals(id)) {
                save(context, mode, etag);
                return;
            }
        }
        Log.i(TAG, "The picked mode was deleted or has no schedule any more: back to the in-app schedule");
        pick(context, null);
    }

    private static void save(Context context, Mode mode, String etag) {
        prefs(context).edit().putString("id", mode.id).putString("name", mode.name)
                .putBoolean("enabled", mode.schedule.enabled).putBoolean("active", mode.active)
                .putString("condition", mode.condition).putString("etag", etag).remove("no_root").commit();
    }

    private static String etag(Context context) {
        return Settings.Global.getString(context.getContentResolver(), ETAG);
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("android_mode", Context.MODE_PRIVATE);
    }
}
