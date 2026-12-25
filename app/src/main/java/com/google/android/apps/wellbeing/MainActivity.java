package com.google.android.apps.wellbeing;

import android.app.Activity;
import android.app.TimePickerDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.format.DateFormat;
import android.text.format.DateUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.time.format.TextStyle;
import java.time.temporal.WeekFields;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Status and Bedtime schedule screen; also the configuration activity of the app's own Bedtime mode. */
public final class MainActivity extends Activity {
    /** Settings.ACTION_NOTIFICATION_POLICY_ACCESS_DETAIL_SETTINGS, which the public SDK leaves out. */
    private static final String ACTION_ACCESS_DETAIL =
            "android.settings.NOTIFICATION_POLICY_ACCESS_DETAIL_SETTINGS";

    private TextView status;
    private Button access;
    private Button toggle;
    private TextView sourceHint;
    private RadioGroup sources;
    private LinearLayout inApp;
    private Switch useSchedule;
    private Button start;
    private Button end;
    private final CheckBox[] dayBoxes = new CheckBox[7];
    private final DayOfWeek[] dayOrder = new DayOfWeek[7];
    private Button editMode;
    private TextView next;
    /** Android's schedule modes as of the last resume, or null while loading and without root. */
    private List<AndroidModes.Mode> modes;
    private boolean modesLoaded;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        int pad = (int) (24 * getResources().getDisplayMetrics().density);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad * 2, pad, pad);
        ViewGroup.LayoutParams wide = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);

        status = new TextView(this);
        status.setTextSize(18);
        root.addView(status, wide);
        access = new Button(this);
        access.setText("Grant Do Not Disturb access");
        access.setOnClickListener(v -> openAccessSettings());
        root.addView(access, wide);
        toggle = new Button(this);
        toggle.setOnClickListener(v ->
                change(() -> Bedtime.set(this, Bedtime.state(this) != Bedtime.STATE_ON)));
        root.addView(toggle, wide);

        TextView sourceTitle = new TextView(this);
        sourceTitle.setText("Bedtime follows");
        sourceTitle.setTextSize(18);
        sourceTitle.setPadding(0, pad, 0, pad / 4);
        root.addView(sourceTitle, wide);
        sources = new RadioGroup(this);
        root.addView(sources, wide);
        sourceHint = new TextView(this);
        root.addView(sourceHint, wide);

        inApp = new LinearLayout(this);
        inApp.setOrientation(LinearLayout.VERTICAL);
        root.addView(inApp, wide);
        useSchedule = new Switch(this);
        useSchedule.setText("Bedtime schedule");
        useSchedule.setTextSize(18);
        useSchedule.setPadding(0, pad, 0, pad / 2);
        useSchedule.setOnCheckedChangeListener((v, checked) -> {
            Schedule s = Schedule.load(this);
            if (s.enabled != checked) {
                edit(s.withEnabled(checked));
            }
        });
        inApp.addView(useSchedule, wide);
        start = new Button(this);
        start.setOnClickListener(v -> pickTime(true));
        inApp.addView(start, wide);
        end = new Button(this);
        end.setOnClickListener(v -> pickTime(false));
        inApp.addView(end, wide);

        DayOfWeek first = WeekFields.of(Locale.getDefault()).getFirstDayOfWeek();
        for (int i = 0; i < 7; i++) {
            DayOfWeek day = first.plus(i);
            CheckBox box = new CheckBox(this);
            box.setText(day.getDisplayName(TextStyle.FULL, Locale.getDefault()));
            box.setOnCheckedChangeListener((v, checked) -> {
                Schedule s = Schedule.load(this);
                if (s.hasDay(day) != checked) {
                    edit(s.withDay(day, checked));
                }
            });
            dayOrder[i] = day;
            dayBoxes[i] = box;
            inApp.addView(box, wide);
        }

        editMode = new Button(this);
        editMode.setText("Edit in Settings");
        root.addView(editMode, wide);
        next = new TextView(this);
        next.setPadding(0, pad / 2, 0, 0);
        root.addView(next, wide);

        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        scroll.addView(root);
        setContentView(scroll);
    }

    /** Opens this app's own Do Not Disturb access page, or the list of all apps where that page is missing. */
    private void openAccessSettings() {
        try {
            startActivity(new Intent(ACTION_ACCESS_DETAIL, Uri.fromParts("package", getPackageName(), null)));
        } catch (ActivityNotFoundException e) {
            startActivity(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS));
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        change(() -> {});
        AndroidModes.EXECUTOR.execute(() -> {
            List<AndroidModes.Mode> read = AndroidModes.list(this);
            runOnUiThread(() -> {
                modes = read;
                modesLoaded = true;
            });
        });
        // Root may have been granted or revoked since the last sync.
        change(() -> ScheduleReceiver.sync(this, false));
    }

    private void pickTime(boolean isStart) {
        Schedule s = Schedule.load(this);
        int minute = isStart ? s.startMinute : s.endMinute;
        new TimePickerDialog(this, (picker, h, m) -> {
            Schedule current = Schedule.load(this);
            edit(isStart ? current.withStart(h * 60 + m) : current.withEnd(h * 60 + m));
        }, minute / 60, minute % 60, DateFormat.is24HourFormat(this)).show();
    }

    private void edit(Schedule schedule) {
        schedule.save(this);
        change(() -> ScheduleReceiver.sync(this, true));
    }

    private void pickSource(AndroidModes.Mode mode) {
        change(() -> {
            AndroidModes.pick(this, mode);
            ScheduleReceiver.sync(this, true);
        });
    }

    /** Runs the change off the main thread, then shows the result. */
    private void change(Runnable change) {
        AndroidModes.EXECUTOR.execute(() -> {
            change.run();
            AndroidModes.Mode picked = AndroidModes.picked(this);
            int state = Bedtime.state(this);
            runOnUiThread(() -> show(picked, state));
        });
    }

    private void show(AndroidModes.Mode picked, int state) {
        boolean granted = Bedtime.hasPolicyAccess(this);
        boolean on = state == Bedtime.STATE_ON;
        status.setText("Stands in for Digital Wellbeing so the Pixel Watch app syncs Do Not Disturb "
                + "and Bedtime.\n\nDo Not Disturb access: " + (granted ? "granted" : "not granted")
                + "\nBedtime: " + (state == Bedtime.STATE_UNAVAILABLE ? "unavailable" : on ? "on" : "off") + "\n");
        access.setEnabled(!granted);
        toggle.setEnabled(state != Bedtime.STATE_UNAVAILABLE);
        toggle.setText(on ? "Turn Bedtime off" : "Turn Bedtime on");

        showSources(picked);
        if (modes != null) {
            sourceHint.setText(modes.isEmpty() ? "Android has no mode with a time schedule. Add one in "
                    + "Settings > Modes to use it here." : "");
        } else if (!modesLoaded) {
            sourceHint.setText("Looking for Android's modes…");
        } else {
            sourceHint.setText((AndroidModes.isPicked(this) ? "Root isn't available, so the schedule below is used "
                    + "instead of the Android mode you picked. " : "Optional: with root, Bedtime can follow a mode "
                    + "from Settings > Modes instead. ") + "Give this app superuser access, then reopen it.");
        }
        sourceHint.setVisibility(sourceHint.length() == 0 ? View.GONE : View.VISIBLE);

        inApp.setVisibility(picked == null ? View.VISIBLE : View.GONE);
        editMode.setVisibility(picked == null ? View.GONE : View.VISIBLE);
        Schedule s = Schedule.load(this);
        useSchedule.setChecked(s.enabled);
        start.setText("Starts " + time(s.startMinute));
        end.setText("Ends " + time(s.endMinute) + (s.endMinute <= s.startMinute ? " (next day)" : ""));
        for (int i = 0; i < 7; i++) {
            dayBoxes[i].setChecked(s.hasDay(dayOrder[i]));
        }
        if (picked != null) {
            editMode.setOnClickListener(v -> startActivity(
                    new Intent(Settings.ACTION_AUTOMATIC_ZEN_RULE_SETTINGS)
                            .putExtra(Settings.EXTRA_AUTOMATIC_ZEN_RULE_ID, picked.id)));
        }
        showNext(picked != null ? picked.schedule : s, picked);
    }

    private void showSources(AndroidModes.Mode picked) {
        List<AndroidModes.Mode> shown = new ArrayList<>(modes != null ? modes
                : picked != null ? Collections.singletonList(picked) : Collections.emptyList());
        sources.setOnCheckedChangeListener(null);
        sources.removeAllViews();
        addSource(0, "The schedule in this app", picked == null);
        for (int i = 0; i < shown.size(); i++) {
            AndroidModes.Mode mode = shown.get(i);
            addSource(i + 1, mode.name + " (Android mode): " + describe(mode.schedule),
                    picked != null && picked.id.equals(mode.id));
        }
        sources.setOnCheckedChangeListener((group, id) -> pickSource(id == 0 ? null : shown.get(id - 1)));
    }

    private void addSource(int id, String text, boolean checked) {
        RadioButton button = new RadioButton(this);
        button.setId(id);
        button.setText(text);
        button.setChecked(checked);
        sources.addView(button);
    }

    private String describe(Schedule s) {
        StringBuilder days = new StringBuilder();
        int count = 0;
        for (DayOfWeek day : dayOrder) {
            if (s.hasDay(day)) {
                days.append(count++ == 0 ? "" : ", ").append(day.getDisplayName(TextStyle.SHORT, Locale.getDefault()));
            }
        }
        return time(s.startMinute) + " – " + time(s.endMinute) + ", " + (count == 7 ? "every day" : days)
                + (s.enabled ? "" : ", turned off in Settings");
    }

    private void showNext(Schedule s, AndroidModes.Mode picked) {
        Schedule.Transition t = s.next(ZonedDateTime.now());
        if (t != null) {
            next.setText("Next: Bedtime turns " + (t.start ? "on " : "off ")
                    + DateUtils.formatDateTime(this, t.millis, DateUtils.FORMAT_SHOW_WEEKDAY
                    | DateUtils.FORMAT_ABBREV_WEEKDAY | DateUtils.FORMAT_SHOW_TIME));
        } else {
            next.setText(s.enabled && picked == null
                    ? "Pick at least one day, and an end time different from the start." : "");
        }
    }

    private String time(int minute) {
        LocalTime t = LocalTime.of(minute / 60, minute % 60);
        return DateUtils.formatDateTime(this,
                ZonedDateTime.now().with(t).toInstant().toEpochMilli(), DateUtils.FORMAT_SHOW_TIME);
    }
}
