package com.google.android.apps.wellbeing;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

/**
 * Runs when any mode changed while one of Android's modes is picked. Catches what no broadcast tells an app
 * about: an edited schedule, or the mode turning on while Do Not Disturb was already on.
 */
public final class ModeChangeJob extends JobService {
    private static final int JOB_ID = 1;

    /** Watches for changes while a mode is picked, and stops otherwise. Not kept across reboots. */
    static void update(Context context) {
        JobScheduler jobs = context.getSystemService(JobScheduler.class);
        if (!AndroidModes.isPicked(context)) {
            jobs.cancel(JOB_ID);
        } else if (jobs.getPendingJob(JOB_ID) == null) {
            watch(context);
        }
    }

    private static void watch(Context context) {
        context.getSystemService(JobScheduler.class).schedule(
                new JobInfo.Builder(JOB_ID, new ComponentName(context, ModeChangeJob.class))
                        .addTriggerContentUri(new JobInfo.TriggerContentUri(AndroidModes.changeUri(), 0))
                        .setTriggerContentUpdateDelay(1000)
                        .setTriggerContentMaxDelay(5000)
                        .build());
    }

    @Override
    public boolean onStartJob(JobParameters params) {
        AndroidModes.EXECUTOR.execute(() -> {
            ScheduleReceiver.sync(this, false);
            if (AndroidModes.isPicked(this)) {
                // Scheduling the same job again ends this run without missing changes made meanwhile.
                watch(this);
            } else {
                jobFinished(params, false);
            }
        });
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return true;
    }
}
