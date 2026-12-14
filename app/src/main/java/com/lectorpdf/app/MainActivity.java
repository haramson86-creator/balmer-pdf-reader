package com.lectorpdf.app;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

public class MainActivity extends Activity {
    private static final int PICK_PDF = 1;
    private static final String KEY_URI = "uri";

    private TextView title, message, counter;
    private PdfView pdfView;
    private Uri current;
    private int loadId;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(33, 33, 33));
        root.setFitsSystemWindows(true);

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(16), dp(8), dp(8), dp(8));
        title = text(18);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        title.setText("Balmer PDF Reader");
        bar.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        counter = text(14);
        counter.setPadding(dp(8), 0, dp(8), 0);
        bar.addView(counter);
        Button open = new Button(this);
        open.setText("Abrir");
        open.setOnClickListener(v -> pick());
        bar.addView(open);
        root.addView(bar);

        FrameLayout body = new FrameLayout(this);
        pdfView = new PdfView(this);
        pdfView.setPageListener((page, total) -> counter.setText(page + " / " + total));
        body.addView(pdfView);
        message = text(16);
        message.setGravity(Gravity.CENTER);
        message.setPadding(dp(32), dp(32), dp(32), dp(32));
        body.addView(message);
        root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);

        String saved = state == null ? null : state.getString(KEY_URI);
        String path = getIntent().getStringExtra("path");
        Uri uri = saved != null ? Uri.parse(saved)
                : path != null ? Uri.fromFile(new File(path)) : uriFrom(getIntent());
        if (uri != null) load(uri);
        else showMessage("Pulsa «Abrir» para elegir un PDF");
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (current != null) out.putString(KEY_URI, current.toString());
    }

    @Override
    protected void onDestroy() {
        loadId++;
        pdfView.close();
        super.onDestroy();
    }

    @SuppressWarnings("deprecation")
    private static Uri uriFrom(Intent intent) {
        if (Intent.ACTION_VIEW.equals(intent.getAction())) return intent.getData();
        if (Intent.ACTION_SEND.equals(intent.getAction())) return intent.getParcelableExtra(Intent.EXTRA_STREAM);
        return null;
    }

    private void pick() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/pdf");
        startActivityForResult(i, PICK_PDF);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (request == PICK_PDF && result == RESULT_OK && data != null && data.getData() != null) {
            load(data.getData());
        }
    }

    /** Copia el PDF a la caché (PdfRenderer necesita un archivo con acceso aleatorio) y lo muestra. */
    private void load(Uri uri) {
        current = uri;
        final int id = ++loadId;
        pdfView.close();
        counter.setText("");
        title.setText("Balmer PDF Reader");
        showMessage("Cargando…");
        new Thread(() -> {
            File tmp = null;
            try {
                String name = nameOf(uri);
                tmp = File.createTempFile("doc", ".pdf", getCacheDir());
                try (InputStream in = getContentResolver().openInputStream(uri);
                     OutputStream out = new FileOutputStream(tmp)) {
                    byte[] buf = new byte[65536];
                    for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
                }
                PdfDoc doc = new PdfDoc(ParcelFileDescriptor.open(tmp, ParcelFileDescriptor.MODE_READ_ONLY));
                Recents.add(this, name, "file".equals(uri.getScheme()) ? uri.getPath() : null, tmp);
                runOnUiThread(() -> {
                    if (id != loadId) { doc.close(); return; }
                    title.setText(name);
                    message.setVisibility(View.GONE);
                    pdfView.setDocument(doc);
                });
            } catch (SecurityException e) {
                fail(id, "No se puede abrir: el PDF está protegido con contraseña o no hay permiso para leerlo.");
            } catch (Exception e) {
                fail(id, "No se pudo abrir el PDF. Puede que esté dañado o ya no exista.");
            } finally {
                // El descriptor abierto sigue siendo válido después de borrar el archivo.
                if (tmp != null) tmp.delete();
            }
        }).start();
    }

    private void fail(int id, String text) {
        runOnUiThread(() -> { if (id == loadId) showMessage(text); });
    }

    private String nameOf(Uri uri) {
        try (Cursor c = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst() && c.getString(0) != null) return c.getString(0);
        } catch (Exception ignored) { }
        String last = uri.getLastPathSegment();
        return last != null ? last : "Documento PDF";
    }

    private void showMessage(String s) {
        message.setText(s);
        message.setVisibility(View.VISIBLE);
    }

    private TextView text(int sp) {
        TextView t = new TextView(this);
        t.setTextColor(Color.WHITE);
        t.setTextSize(sp);
        return t;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
