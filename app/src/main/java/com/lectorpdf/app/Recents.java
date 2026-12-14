package com.lectorpdf.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Historial de los últimos documentos abiertos, guardado solo en el teléfono. */
final class Recents {
    private static final int MAX = 20;

    static class Entry {
        String path, name;
        long size, time;
    }

    /**
     * Anota un documento. Si llegó desde otra app (sin ruta propia), el permiso para leerlo
     * caduca, así que se conserva una copia privada moviendo el archivo temporal.
     */
    static synchronized void add(Context c, String name, String path, File tmp) {
        Entry e = new Entry();
        e.name = name.toLowerCase().endsWith(".pdf") ? name.substring(0, name.length() - 4) : name;
        e.size = tmp.length();
        e.time = System.currentTimeMillis();
        if (path == null) {
            File dir = new File(c.getFilesDir(), "recent");
            File copy = new File(dir, Integer.toHexString((e.name + ":" + e.size).hashCode()) + ".pdf");
            if ((!dir.isDirectory() && !dir.mkdirs()) || !tmp.renameTo(copy)) return;
            path = copy.getPath();
        }
        e.path = path;
        List<Entry> list = list(c);
        List<Entry> kept = new ArrayList<>();
        kept.add(e);
        for (Entry old : list) {
            if (old.path.equals(e.path)) continue;
            if (kept.size() < MAX) kept.add(old);
            else deleteCopy(c, old);
        }
        save(c, kept);
    }

    static synchronized List<Entry> list(Context c) {
        List<Entry> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs(c).getString("list", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Entry e = new Entry();
                e.path = o.getString("path");
                e.name = o.getString("name");
                e.size = o.getLong("size");
                e.time = o.getLong("time");
                if (new File(e.path).exists()) out.add(e);
            }
        } catch (Exception ignored) { }
        return out;
    }

    static synchronized void clear(Context c) {
        for (Entry e : list(c)) deleteCopy(c, e);
        prefs(c).edit().clear().apply();
    }

    /** Solo borra las copias privadas, nunca los documentos del usuario. */
    private static void deleteCopy(Context c, Entry e) {
        if (e.path.startsWith(new File(c.getFilesDir(), "recent").getPath())) new File(e.path).delete();
    }

    private static void save(Context c, List<Entry> list) {
        try {
            JSONArray a = new JSONArray();
            for (Entry e : list) {
                a.put(new JSONObject().put("path", e.path).put("name", e.name)
                        .put("size", e.size).put("time", e.time));
            }
            prefs(c).edit().putString("list", a.toString()).apply();
        } catch (Exception ignored) { }
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("recents", Context.MODE_PRIVATE);
    }
}
