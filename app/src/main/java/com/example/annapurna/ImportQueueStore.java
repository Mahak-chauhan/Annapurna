package com.example.annapurna;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.List;

/** Persists pasted recipe links that could not be imported while offline. */
public final class ImportQueueStore {
    static final int MAX_QUEUED = 50;
    private static final String PREFS = "import_queue";
    private static final String KEY_URLS = "queued_urls";

    private ImportQueueStore() {}

    public static boolean isOnline(Context context) {
        if (context == null) return false;
        ConnectivityManager cm = (ConnectivityManager)
                context.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return false;
        Network network = cm.getActiveNetwork();
        if (network == null) return false;
        NetworkCapabilities caps = cm.getNetworkCapabilities(network);
        return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }

    /** Returns true when the link was newly queued. */
    public static synchronized boolean enqueue(Context context, String url) {
        if (context == null || url == null || url.trim().isEmpty()) return false;
        List<String> queue = load(context);
        String clean = url.trim();
        if (queue.contains(clean) || queue.size() >= MAX_QUEUED) return false;
        queue.add(clean);
        save(context, queue);
        return true;
    }

    public static synchronized List<String> queuedUrls(Context context) {
        return context == null ? new ArrayList<>() : load(context);
    }

    /** Removes and returns the oldest queued link, or empty string. */
    public static synchronized String poll(Context context) {
        if (context == null) return "";
        List<String> queue = load(context);
        if (queue.isEmpty()) return "";
        String first = queue.remove(0);
        save(context, queue);
        return first;
    }

    public static synchronized int size(Context context) {
        return context == null ? 0 : load(context).size();
    }

    private static List<String> load(Context context) {
        List<String> out = new ArrayList<>();
        String raw = prefs(context).getString(KEY_URLS, "[]");
        try {
            JSONArray arr = new JSONArray(raw == null ? "[]" : raw);
            for (int i = 0; i < arr.length(); i++) {
                String v = arr.optString(i, "").trim();
                if (!v.isEmpty() && !out.contains(v)) out.add(v);
            }
        } catch (Exception ignored) {
            // Corrupt queue data should never block importing.
        }
        return out;
    }

    private static void save(Context context, List<String> queue) {
        JSONArray arr = new JSONArray();
        for (String url : queue) arr.put(url);
        prefs(context).edit().putString(KEY_URLS, arr.toString()).apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
