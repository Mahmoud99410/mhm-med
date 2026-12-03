package com.mahmoud.mhm;

import android.app.job.JobParameters;
import android.app.job.JobService;

/** Scheduled backup to the user's chosen file (Google Drive or elsewhere). */
public class BackupJob extends JobService {
    @Override
    public boolean onStartJob(JobParameters params) {
        new Thread(() -> {
            String err = Backup.run(getApplicationContext());
            if (err != null) Backup.notifyFailure(getApplicationContext(), err);
            jobFinished(params, err != null);
        }).start();
        return true;
    }

    @Override public boolean onStopJob(JobParameters params) { return true; }
}
