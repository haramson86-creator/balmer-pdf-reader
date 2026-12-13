package com.lectorpdf.app;

import android.app.Activity;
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

    static void check(Activity activity) {
        new Thread(() -> {
            try {
                ByteArrayOutputStream body = new ByteArrayOutputStream();
                try (InputStream in = open(LATEST)) { copy(in, body); }
                JSONObject release = new JSONObject(body.toString("UTF-8"));
                int code = Integer.parseInt(release.getString("tag_name").substring(1));
                long installed = activity.getPackageManager()
                        .getPackageInfo(activity.getPackageName(), 0).versionCode;
                if (code <= installed) return;
                JSONArray assets = release.getJSONArray("assets");
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject asset = assets.getJSONObject(i);
                    if (!asset.getString("name").endsWith(".apk")) continue;
                    String url = asset.getString("browser_download_url");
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
                    return;
                }
            } catch (Exception ignored) {
                // Sin internet o sin publicaciones: la app sigue funcionando igual.
            }
        }).start();
    }

    private static void install(Activity activity, String url) {
        Toast.makeText(activity, "Descargando actualización…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            PackageInstaller installer = activity.getPackageManager().getPackageInstaller();
            try {
                int id = installer.createSession(new PackageInstaller.SessionParams(
                        PackageInstaller.SessionParams.MODE_FULL_INSTALL));
                try (PackageInstaller.Session session = installer.openSession(id)) {
                    try (InputStream in = open(url);
                         OutputStream out = session.openWrite("app.apk", 0, -1)) {
                        copy(in, out);
                        session.fsync(out);
                    }
                    int flags = PendingIntent.FLAG_UPDATE_CURRENT
                            | (android.os.Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
                    session.commit(PendingIntent.getBroadcast(activity, id,
                            new Intent(activity, InstallReceiver.class), flags).getIntentSender());
                }
            } catch (Exception e) {
                activity.runOnUiThread(() -> Toast.makeText(activity,
                        "No se pudo descargar la actualización", Toast.LENGTH_LONG).show());
            }
        }).start();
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
