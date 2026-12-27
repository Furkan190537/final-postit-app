package com.deu.finalpostit;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

public class PostItWidgetProvider extends AppWidgetProvider {
    public static final String ACTION_REFRESH = "com.deu.finalpostit.ACTION_REFRESH";
    public static final String ACTION_PREV    = "com.deu.finalpostit.ACTION_PREV";
    public static final String ACTION_NEXT    = "com.deu.finalpostit.ACTION_NEXT";
    public static final String ACTION_TODAY   = "com.deu.finalpostit.ACTION_TODAY";
    public static final String ACTION_TOGGLE  = "com.deu.finalpostit.ACTION_TOGGLE";
    public static final String EXTRA_TASK_ID  = "task_id";

    private static final int[] ROW_IDS  = { R.id.task_row_0, R.id.task_row_1, R.id.task_row_2, R.id.task_row_3, R.id.task_row_4 };
    private static final int[] CHK_IDS  = { R.id.task_chk_0, R.id.task_chk_1, R.id.task_chk_2, R.id.task_chk_3, R.id.task_chk_4 };
    private static final int[] META_IDS = { R.id.task_meta_0, R.id.task_meta_1, R.id.task_meta_2, R.id.task_meta_3, R.id.task_meta_4 };
    private static final int[] TXT_IDS  = { R.id.task_text_0, R.id.task_text_1, R.id.task_text_2, R.id.task_text_3, R.id.task_text_4 };

    public static void triggerSync(Context ctx) {
        Intent i = new Intent(ctx, PostItWidgetProvider.class);
        i.setAction(ACTION_REFRESH);
        ctx.sendBroadcast(i);
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        renderAll(context, SyncStore.getCachedStore(context), "Güncelleniyor...");
        final PendingResult pr = goAsync();
        new Thread(() -> {
            try {
                JSONObject remote = SyncStore.fetchFromGist(context);
                renderAll(context, remote, "Senkron ✓");
            } finally {
                pr.finish();
            }
        }).start();
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        String act = intent.getAction();
        if (act == null) return;

        if (ACTION_PREV.equals(act) || ACTION_NEXT.equals(act)) {
            shiftDay(context, ACTION_NEXT.equals(act) ? 1 : -1);
            renderAll(context, SyncStore.getCachedStore(context), "Senkron");
            return;
        }
        if (ACTION_TODAY.equals(act)) {
            SyncStore.setSelectedDate(context, SyncStore.getTurkeyDate());
            renderAll(context, SyncStore.getCachedStore(context), "Senkron");
            return;
        }
        if (ACTION_TOGGLE.equals(act)) {
            String taskId = intent.getStringExtra(EXTRA_TASK_ID);
            JSONObject updated = SyncStore.toggleTaskLocal(context, taskId);
            renderAll(context, updated, "Kaydediliyor...");
            final PendingResult pr = goAsync();
            new Thread(() -> {
                try {
                    boolean ok = SyncStore.pushToGist(context, updated);
                    renderAll(context, updated, ok ? "Senkron ✓" : "Yerel kayıt");
                } finally {
                    pr.finish();
                }
            }).start();
            return;
        }
        if (ACTION_REFRESH.equals(act)) {
            renderAll(context, SyncStore.getCachedStore(context), "Yenileniyor...");
            final PendingResult pr = goAsync();
            new Thread(() -> {
                try {
                    JSONObject remote = SyncStore.fetchFromGist(context);
                    renderAll(context, remote, "Senkron ✓");
                } finally {
                    pr.finish();
                }
            }).start();
        }
    }

    private static void shiftDay(Context ctx, int delta) {
        JSONObject store = SyncStore.getCachedStore(ctx);
        if (store == null) return;
        try {
            JSONArray days = store.getJSONObject("data").getJSONArray("days");
            String cur = SyncStore.getSelectedDate(ctx);
            int idx = findDayIndex(days, cur);
            int next = idx + delta;
            if (next >= 0 && next < days.length()) {
                SyncStore.setSelectedDate(ctx, days.getJSONObject(next).getString("date"));
            }
        } catch (Exception ignored) {}
    }

    private static int findDayIndex(JSONArray days, String targetDate) {
        for (int i = 0; i < days.length(); i++) {
            if (targetDate.equals(days.optJSONObject(i).optString("date"))) return i;
        }
        if (days.length() == 0) return -1;
        String first = days.optJSONObject(0).optString("date");
        return (targetDate.compareTo(first) < 0) ? 0 : (days.length() - 1);
    }

    private static String computeNextExam(JSONArray courses) {
        try {
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            sdf.setTimeZone(TimeZone.getTimeZone("Europe/Istanbul"));
            Date today = sdf.parse(SyncStore.getTurkeyDate());
            long bestDiff = Long.MAX_VALUE;
            String bestName = "";
            String bestTime = "";
            for (int i = 0; i < courses.length(); i++) {
                JSONObject c = courses.getJSONObject(i);
                Date ed = sdf.parse(c.getString("examDate"));
                long diff = Math.round((ed.getTime() - today.getTime()) / 86400000.0);
                if (diff >= 0 && diff < bestDiff) {
                    bestDiff = diff;
                    bestName = c.optString("short");
                    bestTime = c.optString("examTime");
                }
            }
            if (bestDiff == Long.MAX_VALUE) return "Finaller bitti!";
            if (bestDiff == 0) return "BUGÜN: " + bestName + " (" + bestTime + ")";
            if (bestDiff == 1) return "YARIN: " + bestName + " (" + bestTime + ")";
            return bestName + "'e " + bestDiff + " gün";
        } catch (Exception e) {
            return "Final Kampı";
        }
    }

    public static void renderAll(Context ctx, JSONObject store, String statusNote) {
        AppWidgetManager mgr = AppWidgetManager.getInstance(ctx);
        int[] ids = mgr.getAppWidgetIds(new ComponentName(ctx, PostItWidgetProvider.class));
        if (ids == null || ids.length == 0) return;

        RemoteViews views = new RemoteViews(ctx.getPackageName(), R.layout.widget_postit);

        // Open Full App intents
        Intent openIntent = new Intent(ctx, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPi = PendingIntent.getActivity(ctx, 100, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.btn_open_full, openPi);
        views.setOnClickPendingIntent(R.id.date_header, openPi);

        // Header button broadcasts
        views.setOnClickPendingIntent(R.id.btn_prev, makeActionPi(ctx, ACTION_PREV, 101));
        views.setOnClickPendingIntent(R.id.btn_next, makeActionPi(ctx, ACTION_NEXT, 102));
        views.setOnClickPendingIntent(R.id.btn_refresh, makeActionPi(ctx, ACTION_REFRESH, 103));
        views.setOnClickPendingIntent(R.id.txt_day_badge, makeActionPi(ctx, ACTION_TODAY, 104));

        for (int i = 0; i < ROW_IDS.length; i++) {
            views.setViewVisibility(ROW_IDS[i], View.GONE);
        }

        if (!SyncStore.isConfigured(ctx)) {
            views.setTextViewText(R.id.txt_countdown, "Kurulum");
            views.setTextViewText(R.id.txt_date, "Uygulamaya dokun");
            views.setTextViewText(R.id.txt_subtitle, "1 kerelik QR linkini yapıştır ve bağla");
            views.setTextViewText(R.id.txt_progress, "PC ile 2 yönlü senkron hazır");
            mgr.updateAppWidget(ids, views);
            return;
        }

        if (store == null) {
            views.setTextViewText(R.id.txt_countdown, "...");
            views.setTextViewText(R.id.txt_date, "Bağlanıyor...");
            views.setTextViewText(R.id.txt_subtitle, "Yenilemek için ↻ tuşuna bas");
            views.setTextViewText(R.id.txt_progress, statusNote);
            mgr.updateAppWidget(ids, views);
            return;
        }

        try {
            JSONObject data = store.getJSONObject("data");
            JSONArray courses = data.getJSONArray("courses");
            JSONArray days = data.getJSONArray("days");
            String todayStr = SyncStore.getTurkeyDate();
            String selDate = SyncStore.getSelectedDate(ctx);
            int idx = findDayIndex(days, selDate);
            if (idx < 0) return;

            JSONObject day = days.getJSONObject(idx);
            String dayDate = day.getString("date");
            views.setTextViewText(R.id.txt_countdown, computeNextExam(courses));
            views.setTextViewText(R.id.txt_date, day.optString("label"));
            views.setTextViewText(R.id.txt_subtitle, day.optString("subtitle"));

            if (!dayDate.equals(todayStr)) {
                views.setTextViewText(R.id.txt_day_badge, "BUGÜNE DÖN");
            } else if (day.optBoolean("isExam", false)) {
                views.setTextViewText(R.id.txt_day_badge, "SINAV");
            } else if (day.optBoolean("isOff", false)) {
                views.setTextViewText(R.id.txt_day_badge, "OFF");
            } else {
                views.setTextViewText(R.id.txt_day_badge, "BUGÜN");
            }

            JSONArray tasks = day.getJSONArray("tasks");
            int doneCount = 0;
            for (int i = 0; i < tasks.length(); i++) {
                if (tasks.getJSONObject(i).optBoolean("done", false)) doneCount++;
            }
            views.setTextViewText(R.id.txt_progress, doneCount + " / " + tasks.length() + " görev  •  " + statusNote);

            int shown = Math.min(tasks.length(), ROW_IDS.length);
            for (int i = 0; i < shown; i++) {
                JSONObject t = tasks.getJSONObject(i);
                String tid = t.optString("id");
                String course = t.optString("course");
                String dur = t.optString("duration");
                String txt = t.optString("text");
                boolean done = t.optBoolean("done", false);

                views.setViewVisibility(ROW_IDS[i], View.VISIBLE);
                views.setTextViewText(CHK_IDS[i], done ? "☑" : "☐");
                views.setTextColor(CHK_IDS[i], done ? Color.parseColor("#16A34A") : Color.parseColor("#78350F"));
                views.setTextViewText(META_IDS[i], course + " • " + dur);
                views.setTextColor(META_IDS[i], SyncStore.getCourseColor(course));
                views.setTextViewText(TXT_IDS[i], txt);
                views.setTextColor(TXT_IDS[i], done ? Color.parseColor("#92400E") : Color.parseColor("#292524"));
                views.setInt(TXT_IDS[i], "setPaintFlags",
                        done ? (Paint.STRIKE_THRU_TEXT_FLAG | Paint.ANTI_ALIAS_FLAG) : Paint.ANTI_ALIAS_FLAG);

                Intent tog = new Intent(ctx, PostItWidgetProvider.class);
                tog.setAction(ACTION_TOGGLE);
                tog.putExtra(EXTRA_TASK_ID, tid);
                PendingIntent togPi = PendingIntent.getBroadcast(ctx, 200 + i, tog,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                views.setOnClickPendingIntent(ROW_IDS[i], togPi);
            }
        } catch (Exception ignored) {}

        mgr.updateAppWidget(ids, views);
    }

    private static PendingIntent makeActionPi(Context ctx, String action, int reqCode) {
        Intent i = new Intent(ctx, PostItWidgetProvider.class);
        i.setAction(action);
        return PendingIntent.getBroadcast(ctx, reqCode, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
