package com.lectorpdf.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.format.DateUtils;
import android.text.format.Formatter;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.io.File;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Pantalla principal: lista y búsqueda de los PDF del teléfono. */
public class LibraryActivity extends Activity {
    private static final int PICK = 1, PERMISSION = 2;
    private static final int RED = Color.rgb(229, 57, 53);

    private static class Doc {
        String path, name, key, folder;
        long size, date;
    }

    private final List<Doc> all = new ArrayList<>();
    private final List<Doc> shown = new ArrayList<>();
    private final Adapter adapter = new Adapter();
    private EditText search;
    private TextView subtitle, empty, action;
    private int bg, card, fg, muted;
    private boolean scanning, recentTab;
    private TextView tabAll, tabRecent, clear;
    private static final String SHARE_URL =
            "https://github.com/haramson86-creator/balmer-pdf-reader/releases/latest";

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        boolean dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        bg = dark ? Color.rgb(18, 18, 20) : Color.rgb(246, 246, 249);
        card = dark ? Color.rgb(32, 32, 36) : Color.WHITE;
        fg = dark ? Color.rgb(240, 240, 242) : Color.rgb(24, 24, 28);
        muted = dark ? Color.rgb(160, 160, 168) : Color.rgb(105, 105, 115);
        getWindow().getDecorView().setBackgroundColor(bg);
        getWindow().setStatusBarColor(bg);
        getWindow().setNavigationBarColor(bg);
        getWindow().getDecorView().setSystemUiVisibility(dark ? 0
                : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(20), dp(20), dp(20), dp(12));
        TextView title = text(26, fg);
        title.setText("Balmer PDF Reader");
        title.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(title);
        subtitle = text(14, muted);
        header.addView(subtitle);
        search = new EditText(this);
        search.setHint("Buscar por nombre o carpeta");
        search.setSingleLine(true);
        search.setTextSize(16);
        search.setTextColor(fg);
        search.setHintTextColor(muted);
        search.setBackground(round(card, 28));
        search.setPadding(dp(20), dp(14), dp(20), dp(14));
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { filter(); }
            public void afterTextChanged(Editable s) { }
        });
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.topMargin = dp(16);
        header.addView(search, sp);
        LinearLayout tabs = new LinearLayout(this);
        tabs.setGravity(Gravity.CENTER_VERTICAL);
        tabAll = chip("Todos", v -> selectTab(false));
        tabRecent = chip("Recientes", v -> selectTab(true));
        TextView share = chip("Compartir app", v -> shareApp());
        share.setTextColor(RED);
        tabs.addView(tabAll);
        tabs.addView(tabRecent);
        tabs.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        tabs.addView(share);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, -2);
        tp.topMargin = dp(12);
        header.addView(tabs, tp);
        clear = text(14, RED);
        clear.setText("Borrar historial");
        clear.setPadding(dp(4), dp(10), dp(4), 0);
        clear.setOnClickListener(v -> {
            Recents.clear(this);
            selectTab(true);
        });
        header.addView(clear);
        root.addView(header);

        FrameLayout body = new FrameLayout(this);
        ListView list = new ListView(this);
        list.setAdapter(adapter);
        list.setDivider(null);
        list.setSelector(android.R.color.transparent);
        list.setClipToPadding(false);
        list.setPadding(0, 0, 0, dp(88));
        list.setOnItemClickListener((p, v, i, id) ->
                startActivity(new Intent(this, MainActivity.class).putExtra("path", shown.get(i).path)));
        body.addView(list);

        LinearLayout center = new LinearLayout(this);
        center.setOrientation(LinearLayout.VERTICAL);
        center.setGravity(Gravity.CENTER);
        center.setPadding(dp(32), 0, dp(32), dp(64));
        empty = text(16, muted);
        empty.setGravity(Gravity.CENTER);
        center.addView(empty);
        action = pill("Permitir acceso");
        action.setOnClickListener(v -> askAccess());
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(-2, -2);
        ap.topMargin = dp(20);
        center.addView(action, ap);
        body.addView(center);

        TextView browse = pill("Explorar archivos");
        browse.setElevation(dp(6));
        browse.setOnClickListener(v -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("application/pdf"), PICK));
        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
        bp.setMargins(0, 0, dp(20), dp(20));
        body.addView(browse, bp);
        root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        styleTabs();
        if (state == null) Updater.check(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (recentTab) {
            filter();
        } else if (hasAccess()) {
            scan();
        } else {
            all.clear();
            filter();
        }
    }

    private void selectTab(boolean recent) {
        recentTab = recent;
        styleTabs();
        if (!recent && hasAccess() && all.isEmpty()) scan();
        else filter();
    }

    private void styleTabs() {
        for (TextView t : new TextView[]{tabAll, tabRecent}) {
            boolean on = (t == tabRecent) == recentTab;
            t.setBackground(ripple(on ? RED : card, 20));
            t.setTextColor(on ? Color.WHITE : fg);
        }
    }

    private TextView chip(String label, View.OnClickListener click) {
        TextView t = text(14, fg);
        t.setText(label);
        t.setPadding(dp(16), dp(9), dp(16), dp(9));
        t.setOnClickListener(click);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.rightMargin = dp(8);
        t.setLayoutParams(p);
        return t;
    }

    private void shareApp() {
        startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, "Prueba Balmer PDF Reader. Descarga el APK aquí: " + SHARE_URL),
                "Compartir Balmer PDF Reader"));
    }

    private List<Doc> recentDocs() {
        List<Doc> out = new ArrayList<>();
        for (Recents.Entry e : Recents.list(this)) {
            Doc d = new Doc();
            d.path = e.path;
            d.name = e.name;
            d.folder = "Abierto";
            d.key = normalize(e.name);
            d.size = e.size;
            d.date = e.time;
            out.add(d);
        }
        return out;
    }

    private boolean hasAccess() {
        if (Build.VERSION.SDK_INT >= 30) return Environment.isExternalStorageManager();
        return checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    private void askAccess() {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:" + getPackageName())));
            } catch (Exception e) {
                startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
            }
        } else {
            requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}, PERMISSION);
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        if (hasAccess()) scan();
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (request == PICK && result == RESULT_OK && data != null && data.getData() != null) {
            startActivity(new Intent(this, MainActivity.class)
                    .setAction(Intent.ACTION_VIEW)
                    .setDataAndType(data.getData(), "application/pdf")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        }
    }

    private void scan() {
        if (scanning) return;
        scanning = true;
        filter();
        new Thread(() -> {
            List<Doc> found = new ArrayList<>();
            File base = Environment.getExternalStorageDirectory();
            walk(base, base.getPath(), found, 0);
            found.sort((a, b) -> Long.compare(b.date, a.date));
            runOnUiThread(() -> {
                scanning = false;
                all.clear();
                all.addAll(found);
                filter();
            });
        }).start();
    }

    private void walk(File dir, String base, List<Doc> out, int depth) {
        File[] files = dir.listFiles();
        if (files == null || depth > 12) return;
        for (File f : files) {
            String n = f.getName();
            if (n.startsWith(".")) continue;
            if (f.isDirectory()) {
                // Android/data y Android/obb son privadas de cada app.
                if (!(dir.getName().equals("Android") && (n.equals("data") || n.equals("obb"))))
                    walk(f, base, out, depth + 1);
            } else if (n.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
                Doc d = new Doc();
                d.path = f.getPath();
                d.name = n.substring(0, n.length() - 4);
                String parent = dir.getPath();
                d.folder = parent.equals(base) ? "Almacenamiento interno" : dir.getName();
                d.key = normalize(n + " " + parent.substring(Math.min(base.length(), parent.length())));
                d.size = f.length();
                d.date = f.lastModified();
                out.add(d);
            }
        }
    }

    /** Sin mayúsculas ni acentos, para que «informacion» encuentre «Información». */
    private static String normalize(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }

    private void filter() {
        String[] words = normalize(search.getText().toString().trim()).split("\\s+");
        shown.clear();
        List<Doc> source = recentTab ? recentDocs() : all;
        next:
        for (Doc d : source) {
            for (String w : words) if (!d.key.contains(w)) continue next;
            shown.add(d);
        }
        adapter.notifyDataSetChanged();
        boolean access = recentTab || hasAccess();
        action.setVisibility(access ? View.GONE : View.VISIBLE);
        search.setVisibility(access ? View.VISIBLE : View.GONE);
        clear.setVisibility(recentTab && !source.isEmpty() ? View.VISIBLE : View.GONE);
        boolean loading = !recentTab && scanning;
        if (!access) {
            subtitle.setText("Lector PDF");
            empty.setText("Para mostrar y buscar tus PDF, la app necesita acceso a los archivos del teléfono.");
        } else {
            subtitle.setText(loading && source.isEmpty() ? "Buscando documentos…"
                    : shown.size() + (shown.size() == 1 ? " documento" : " documentos"));
            empty.setText(loading || !shown.isEmpty() ? ""
                    : !source.isEmpty() ? "Ningún PDF coincide con la búsqueda."
                    : recentTab ? "Aún no has abierto ningún documento."
                    : "No se encontraron PDF en el teléfono.");
        }
    }

    private class Adapter extends BaseAdapter {
        public int getCount() { return shown.size(); }
        public Object getItem(int i) { return shown.get(i); }
        public long getItemId(int i) { return i; }

        public View getView(int i, View reuse, ViewGroup parent) {
            if (reuse == null) {
                LinearLayout outer = new LinearLayout(LibraryActivity.this);
                outer.setPadding(dp(16), dp(5), dp(16), dp(5));
                LinearLayout row = new LinearLayout(LibraryActivity.this);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(14), dp(14), dp(14), dp(14));
                row.setBackground(ripple(card, 18));
                TextView badge = text(12, Color.WHITE);
                badge.setText("PDF");
                badge.setTypeface(Typeface.DEFAULT_BOLD);
                badge.setGravity(Gravity.CENTER);
                badge.setBackground(round(RED, 12));
                row.addView(badge, new LinearLayout.LayoutParams(dp(46), dp(54)));
                LinearLayout info = new LinearLayout(LibraryActivity.this);
                info.setOrientation(LinearLayout.VERTICAL);
                info.setPadding(dp(14), 0, 0, 0);
                TextView name = text(16, fg);
                name.setMaxLines(2);
                name.setEllipsize(TextUtils.TruncateAt.END);
                info.addView(name);
                TextView detail = text(13, muted);
                detail.setSingleLine(true);
                detail.setEllipsize(TextUtils.TruncateAt.END);
                detail.setPadding(0, dp(4), 0, 0);
                info.addView(detail);
                row.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
                outer.addView(row, new LinearLayout.LayoutParams(-1, -2));
                outer.setTag(new TextView[]{name, detail});
                reuse = outer;
            }
            TextView[] views = (TextView[]) reuse.getTag();
            Doc d = shown.get(i);
            views[0].setText(d.name);
            views[1].setText(d.folder + " · " + Formatter.formatShortFileSize(LibraryActivity.this, d.size)
                    + " · " + DateUtils.formatDateTime(LibraryActivity.this, d.date,
                    DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_ABBREV_MONTH));
            return reuse;
        }
    }

    private TextView text(int sp, int color) {
        TextView t = new TextView(this);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    private TextView pill(String label) {
        TextView t = text(15, Color.WHITE);
        t.setText(label);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(dp(22), dp(16), dp(22), dp(16));
        t.setBackground(ripple(RED, 28));
        t.setClickable(true);
        return t;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        return g;
    }

    private RippleDrawable ripple(int color, int radius) {
        return new RippleDrawable(ColorStateList.valueOf(0x33888888), round(color, radius), null);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
