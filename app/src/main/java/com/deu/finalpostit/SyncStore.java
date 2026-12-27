package com.deu.finalpostit;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.ProtocolException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

public class SyncStore {
    private static final String PREFS = "final_postit_prefs";
    private static final String K_GIST = "gist_id";
    private static final String K_TOKEN = "gh_token";
    private static final String K_PAGES = "pages_base";
    private static final String K_CACHE = "cached_store";
    private static final String K_SEL_DATE = "selected_date";
    private static final String DEFAULT_PAGES = "https://furkan190537.github.io/final-programi";

    public static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean isConfigured(Context ctx) {
        SharedPreferences p = prefs(ctx);
        return !p.getString(K_GIST, "").isEmpty() && !p.getString(K_TOKEN, "").isEmpty();
    }

    public static String getGistId(Context ctx) { return prefs(ctx).getString(K_GIST, ""); }
    public static String getToken(Context ctx) { return prefs(ctx).getString(K_TOKEN, ""); }
    public static String getPagesBase(Context ctx) { return prefs(ctx).getString(K_PAGES, DEFAULT_PAGES); }

    public static boolean saveFromLink(Context ctx, String rawLink) {
        if (rawLink == null) return false;
        String s = rawLink.trim();
        int hashIdx = s.indexOf('#');
        String queryPart = (hashIdx >= 0) ? s.substring(hashIdx + 1) : s;
        Uri fake = Uri.parse("https://x/?" + queryPart);
        String gist = fake.getQueryParameter("gist");
        String token = fake.getQueryParameter("token");
        if (gist == null || gist.trim().isEmpty() || token == null || token.trim().isEmpty()) {
            return false;
        }
        String base = DEFAULT_PAGES;
        if (s.startsWith("http") && hashIdx > 0) {
            String beforeHash = s.substring(0, hashIdx);
            int lastSlash = beforeHash.lastIndexOf('/');
            if (lastSlash > 8) base = beforeHash.substring(0, lastSlash);
        }
        prefs(ctx).edit()
                .putString(K_GIST, gist.trim())
                .putString(K_TOKEN, token.trim())
                .putString(K_PAGES, base)
                .apply();
        return true;
    }

    public static String getFullUrl(Context ctx) {
        return getPagesBase(ctx) + "/index.html#gist=" + Uri.encode(getGistId(ctx))
                + "&token=" + Uri.encode(getToken(ctx));
    }

    public static String getTurkeyDate() {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        sdf.setTimeZone(TimeZone.getTimeZone("Europe/Istanbul"));
        return sdf.format(new Date());
    }

    public static String getSelectedDate(Context ctx) {
        String s = prefs(ctx).getString(K_SEL_DATE, "");
        return s.isEmpty() ? getTurkeyDate() : s;
    }

    public static void setSelectedDate(Context ctx, String dateStr) {
        prefs(ctx).edit().putString(K_SEL_DATE, dateStr).apply();
    }

    public static JSONObject getCachedStore(Context ctx) {
        String raw = prefs(ctx).getString(K_CACHE, "");
        if (raw.isEmpty()) return null;
        try {
            return new JSONObject(raw);
        } catch (Exception e) {
            return null;
        }
    }

    public static void saveCachedStore(Context ctx, JSONObject store) {
        if (store != null) {
            prefs(ctx).edit().putString(K_CACHE, store.toString()).apply();
        }
    }

    public static int getCourseColor(String course) {
        if (course == null) return Color.parseColor("#0F766E");
        switch (course) {
            case "Circuit I": return Color.parseColor("#DC2626");
            case "Complex": return Color.parseColor("#E11D48");
            case "Semiconductor": return Color.parseColor("#D97706");
            case "Diff Eq": return Color.parseColor("#2563EB");
            case "Logic": return Color.parseColor("#059669");
            case "Lab-I": return Color.parseColor("#7C3AED");
            default: return Color.parseColor("#0F766E");
        }
    }

    public static JSONObject fetchFromGist(Context ctx) {
        if (!isConfigured(ctx)) return null;
        HttpURLConnection conn = null;
        try {
            String urlStr = "https://api.github.com/gists/" + getGistId(ctx) + "?t=" + System.currentTimeMillis();
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(12000);
            conn.setRequestProperty("Authorization", "token " + getToken(ctx));
            conn.setRequestProperty("Accept", "application/vnd.github+json");
            conn.setRequestProperty("User-Agent", "DEU-FinalPostIt-Android");

            int code = conn.getResponseCode();
            if (code != 200) return getCachedStore(ctx);

            String resp = readAll(conn.getInputStream());
            JSONObject gist = new JSONObject(resp);
            String content = gist.getJSONObject("files").getJSONObject("schedule_sync.json").getString("content");
            JSONObject remote = new JSONObject(content);
            saveCachedStore(ctx, remote);
            return remote;
        } catch (Exception e) {
            return getCachedStore(ctx);
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    public static JSONObject toggleTaskLocal(Context ctx, String taskId) {
        JSONObject store = getCachedStore(ctx);
        if (store == null || taskId == null) return store;
        try {
            JSONArray days = store.getJSONObject("data").getJSONArray("days");
            for (int i = 0; i < days.length(); i++) {
                JSONArray tasks = days.getJSONObject(i).getJSONArray("tasks");
                for (int j = 0; j < tasks.length(); j++) {
                    JSONObject t = tasks.getJSONObject(j);
                    if (taskId.equals(t.optString("id"))) {
                        t.put("done", !t.optBoolean("done", false));
                        store.put("updatedAt", System.currentTimeMillis());
                        saveCachedStore(ctx, store);
                        return store;
                    }
                }
            }
        } catch (Exception ignored) {}
        return store;
    }

    public static boolean pushToGist(Context ctx, JSONObject store) {
        if (!isConfigured(ctx) || store == null) return false;
        HttpURLConnection conn = null;
        try {
            JSONObject fileObj = new JSONObject();
            fileObj.put("content", store.toString());
            JSONObject filesObj = new JSONObject();
            filesObj.put("schedule_sync.json", fileObj);
            JSONObject body = new JSONObject();
            body.put("files", filesObj);
            byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);

            String urlStr = "https://api.github.com/gists/" + getGistId(ctx);
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            try {
                conn.setRequestMethod("PATCH");
            } catch (ProtocolException pe) {
                conn.setRequestMethod("POST");
                conn.setRequestProperty("X-HTTP-Method-Override", "PATCH");
            }
            conn.setDoOutput(true);
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(12000);
            conn.setRequestProperty("Authorization", "token " + getToken(ctx));
            conn.setRequestProperty("Accept", "application/vnd.github+json");
            conn.setRequestProperty("User-Agent", "DEU-FinalPostIt-Android");
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");

            try (OutputStream os = conn.getOutputStream()) {
                os.write(bytes);
            }
            int code = conn.getResponseCode();
            return code == 200 || code == 201;
        } catch (Exception e) {
            return false;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String readAll(InputStream is) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
        }
        return sb.toString();
    }
}
