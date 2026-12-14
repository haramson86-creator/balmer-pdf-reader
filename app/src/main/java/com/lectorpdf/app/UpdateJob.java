package com.lectorpdf.app;

import android.app.job.JobParameters;
import android.app.job.JobService;

/** Comprobación periódica de actualizaciones con la app cerrada. */
public class UpdateJob extends JobService {
    @Override
    public boolean onStartJob(JobParameters params) {
        new Thread(() -> {
            try {
                Updater.updateInBackground(this);
            } catch (Exception ignored) {
                // Se reintenta en la siguiente ejecución.
            }
            jobFinished(params, false);
        }).start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return false;
    }
}
