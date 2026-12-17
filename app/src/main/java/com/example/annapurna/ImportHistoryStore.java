// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * History of recipes saved from a pasted or shared link, newest first.
 * Kept in preferences so undoing an import can delete exactly the recipe
 * that import created, without a database migration.
 */
public final class ImportHistoryStore {

    static final String PREFS_NAME = "import_history";
    static final String KEY_ENTRIES = "entries";
    static final int MAX_ENTRIES = 50;

    public static final class Entry {
        public final int recipeId;
        public final String title;
        public final String url;
        public final String source;
        public final long importedAtMillis;

        public Entry(int recipeId, String title, String url, String source, long importedAtMillis) {
            this.recipeId = recipeId;
            this.title = title != null ? title : "";
            this.url = url != null ? url : "";
            this.source = source != null ? source : "";
            this.importedAtMillis = importedAtMillis;
        }
    }

    private ImportHistoryStore() {
    }

    public static boolean isImportUrl(String url) {
        return url != null && (url.startsWith("https://") || url.startsWith("http://"));
    }

    public static synchronized void record(Context context, Entry entry) {
        if (context == null || entry == null || entry.recipeId <= 0 || !isImportUrl(entry.url)) return;
        List<Entry> entries = list(context);
        entries.removeIf(e -> e.recipeId == entry.recipeId);
        entries.add(0, entry);
        while (entries.size() > MAX_ENTRIES) entries.remove(entries.size() - 1);
        save(context, entries);
    }

    public static synchronized List<Entry> list(Context context) {
        if (context == null) return new ArrayList<>();
        String raw = prefs(context).getString(KEY_ENTRIES, "");
        return decode(raw);
    }

    public static synchronized void remove(Context context, int recipeId) {
        if (context == null) return;
        List<Entry> entries = list(context);
        entries.removeIf(e -> e.recipeId == recipeId);
        save(context, entries);
    }

    static String encode(List<Entry> entries) {
        JSONArray array = new JSONArray();
        for (Entry e : entries) {
            try {
                JSONObject obj = new JSONObject();
                obj.put("recipeId", e.recipeId);
                obj.put("title", e.title);
                obj.put("url", e.url);
                obj.put("source", e.source);
                obj.put("importedAtMillis", e.importedAtMillis);
                array.put(obj);
            } catch (JSONException ignored) {
                // Skip an entry that cannot be encoded rather than lose the rest.
            }
        }
        return array.toString();
    }

    static List<Entry> decode(String raw) {
        List<Entry> entries = new ArrayList<>();
        if (raw == null || raw.trim().isEmpty()) return entries;
        try {
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.optJSONObject(i);
                if (obj == null) continue;
                int recipeId = obj.optInt("recipeId", 0);
                String url = obj.optString("url", "");
                if (recipeId <= 0 || !isImportUrl(url)) continue;
                entries.add(new Entry(recipeId, obj.optString("title", ""), url,
                        obj.optString("source", ""), obj.optLong("importedAtMillis", 0L)));
            }
        } catch (JSONException ignored) {
            return new ArrayList<>();
        }
        return entries;
    }

    private static void save(Context context, List<Entry> entries) {
        prefs(context).edit().putString(KEY_ENTRIES, encode(entries)).apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }
}
