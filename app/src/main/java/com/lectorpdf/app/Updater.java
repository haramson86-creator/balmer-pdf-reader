package com.lectorpdf.app;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.os.Build;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Busca la última publicación en GitHub (etiqueta «v<versionCode>») y la instala.
 * Android pide confirmación y solo acepta un APK firmado con la misma clave.
 */
final class Updater {
    private static final String LATEST =
            "https://api.github.com/repos/haramson86-creator/balmer-pdf-reader/releases/latest";

    /** Revisa cada pocas horas, con la app cerrada, e instala sin preguntar si Android lo permite. */
    private static void schedule(Context c) {
        JobScheduler jobs = c.getSystemService(JobScheduler.class);
        if (jobs.getPendingJob(1) != null) return;
        jobs.schedule(new JobInfo.Builder(1, new ComponentName(c, UpdateJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(6 * 60 * 60 * 1000L)
                .build());
    }

    /** Descarga e instala si hay versión nueva. Se llama desde un hilo en segundo plano. */
    static void updateInBackground(Context c) throws Exception {
        ActivityManager.RunningAppProcessInfo me = new ActivityManager.RunningAppProcessInfo();
        ActivityManager.getMyMemoryState(me);
        // Instalar cierra la app: nunca mientras se está usando.
        if (me.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE) return;
        JSONObject release = latest();
        String url = newerApk(c, release);
        if (url != null) download(c, url);
    }

    private static JSONObject latest() throws Exception {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        try (InputStream in = open(LATEST)) { copy(in, body); }
        return new JSONObject(body.toString("UTF-8"));
    }

    @SuppressWarnings("deprecation")
    private static String newerApk(Context c, JSONObject release) throws Exception {
        int code = Integer.parseInt(release.getString("tag_name").substring(1));
        if (code <= c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode) return null;
        JSONArray assets = release.getJSONArray("assets");
        for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.getJSONObject(i);
            if (asset.getString("name").endsWith(".apk")) return asset.getString("browser_download_url");
        }
        return null;
    }

    static void check(Activity activity) {
        schedule(activity);
        new Thread(() -> {
            try {
                JSONObject release = latest();
                String url = newerApk(activity, release);
                if (url == null) return;
                String name = release.optString("name", "Nueva versión");
                String notes = release.optString("body", "");
                activity.runOnUiThread(() -> {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    new AlertDialog.Builder(activity)
                            .setTitle("Actualización disponible")
                            .setMessage(name + "\n\n" + notes)
                            .setPositiveButton("Actualizar", (d, w) -> install(activity, url))
                            .setNegativeButton("Después", null)
                            .show();
                });
            } catch (Exception ignored) {
                // Sin internet o sin publicaciones: la app sigue funcionando igual.
            }
        }).start();
    }

    private static void install(Activity activity, String url) {
        Toast.makeText(activity, "Descargando actualización…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            try {
                download(activity, url);
            } catch (Exception e) {
                activity.runOnUiThread(() -> Toast.makeText(activity,
                        "No se pudo descargar la actualización", Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private static synchronized void download(Context c, String url) throws Exception {
        PackageInstaller installer = c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(c.getPackageName());
        // Android 12+: sin confirmación cuando la app ya se actualizó a sí misma una vez.
        if (Build.VERSION.SDK_INT >= 31) {
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
        }
        int id = installer.createSession(params);
        try (PackageInstaller.Session session = installer.openSession(id)) {
            try (InputStream in = open(url);
                 OutputStream out = session.openWrite("app.apk", 0, -1)) {
                copy(in, out);
                session.fsync(out);
            }
            int flags = PendingIntent.FLAG_UPDATE_CURRENT
                    | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            session.commit(PendingIntent.getBroadcast(c, id,
                    new Intent(c, InstallReceiver.class), flags).getIntentSender());
        }
    }

    private static InputStream open(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(30000);
        if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
        return c.getInputStream();
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buf = new byte[65536];
        for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
    }
}
