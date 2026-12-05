package com.cosyhome.tv;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/**
 * What the "Casa" row shows besides the forecast, all kept in the shared NAS folder so the whole
 * family can change it from a computer or a phone:
 * - messaggio.txt: a message for everyone, shown on every TV until the file is emptied;
 * - calendario.txt: one or more calendar addresses (.ics, such as Google Calendar's private address),
 *   one per line; their next events and birthdays are fetched every hour.
 * calendar_url in cosy.properties works too, for a house without a NAS.
 */
final class Casa {

    static final String MESSAGE_FILE = "messaggio.txt", CALENDAR_FILE = "calendario.txt";
    private static final String TAG = "FamigliaCasa";
    private static final String PREFS = "casa";
    private static final long CALENDAR_EVERY_MS = 3600_000L;
    private static final int MAX_ICS = 2 * 1024 * 1024;

    private Casa() {
    }

    /** From the NAS visit: the message and the calendar addresses, either null when the file is missing. */
    static void fromNas(Context ctx, String message, String calendars) {
        SharedPreferences.Editor e = prefs(ctx).edit();
        e.putString("message", message == null ? "" : message.trim());
        String urls = calendars == null ? "" : calendars.trim();
        if (!urls.equals(prefs(ctx).getString("calendars", ""))) e.remove("fetched");   // new addresses: fetch now
        e.putString("calendars", urls).apply();
    }

    static String message(Context ctx) {
        return prefs(ctx).getString("message", "");
    }

    /** The calendar addresses: the NAS's, and the one built in. */
    private static List<String> addresses(Context ctx) {
        List<String> out = new ArrayList<>();
        String nas = prefs(ctx).getString("calendars", "") + "\n" + ctx.getString(R.string.calendar_url);
        for (String line : nas.split("\\s*\\n\\s*")) {
            String url = line.trim();
            if (url.isEmpty() || url.startsWith("#")) continue;
            if (url.startsWith("webcal://")) url = "https://" + url.substring(9);
            if (url.startsWith("https://") && !out.contains(url)) out.add(url);
        }
        return out;
    }

    /** Fetches the calendars if an hour has passed; true when the events changed. Off the main thread. */
    static boolean refreshCalendar(Context ctx) {
        SharedPreferences p = prefs(ctx);
        List<String> urls = addresses(ctx);
        if (urls.isEmpty()) {
            boolean had = !p.getString("events", "[]").equals("[]");
            p.edit().putString("events", "[]").apply();
            return had;
        }
        if (System.currentTimeMillis() - p.getLong("fetched", 0) < CALENDAR_EVERY_MS) return false;
        Calendar today = Calendar.getInstance();
        today.set(Calendar.HOUR_OF_DAY, 0);
        today.set(Calendar.MINUTE, 0);
        today.set(Calendar.SECOND, 0);
        today.set(Calendar.MILLISECOND, 0);
        List<Agenda.Event> all = new ArrayList<>();
        boolean any = false;
        for (String url : urls) {
            try {
                all.addAll(Agenda.upcoming(fetch(url), today.getTimeInMillis(), 14, 6));
                any = true;
            } catch (Exception e) {
                Log.w(TAG, "calendar: " + e.getMessage());
            }
        }
        if (!any) return false;   // offline: keep the last events
        all.sort((a, b) -> Long.compare(a.start, b.start));
        JSONArray out = new JSONArray();
        try {
            for (int i = 0; i < Math.min(6, all.size()); i++) {
                Agenda.Event e = all.get(i);
                out.put(new JSONObject().put("start", e.start).put("allDay", e.allDay).put("title", e.title));
            }
        } catch (org.json.JSONException e) {
            return false;
        }
        String json = out.toString();
        boolean changed = !json.equals(p.getString("events", "[]"));
        p.edit().putString("events", json).putLong("fetched", System.currentTimeMillis()).apply();
        return changed;
    }

    /** The coming events, soonest first, as last fetched; past ones dropped. */
    static List<Agenda.Event> events(Context ctx) {
        List<Agenda.Event> out = new ArrayList<>();
        long now = System.currentTimeMillis();
        Calendar today = Calendar.getInstance();
        today.set(Calendar.HOUR_OF_DAY, 0);
        today.set(Calendar.MINUTE, 0);
        try {
            JSONArray a = new JSONArray(prefs(ctx).getString("events", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                long start = o.getLong("start");
                boolean allDay = o.optBoolean("allDay");
                if (allDay ? start < today.getTimeInMillis() : start < now - 3600_000L) continue;
                out.add(new Agenda.Event(start, allDay, o.optString("title", "")));
            }
        } catch (org.json.JSONException ignored) {
        }
        return out;
    }

    private static String fetch(String address) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(address).openConnection();
        try {
            conn.setConnectTimeout(10_000);
            conn.setReadTimeout(15_000);
            conn.setInstanceFollowRedirects(true);
            if (conn.getResponseCode() != 200) throw new java.io.IOException("HTTP " + conn.getResponseCode());
            try (InputStream in = conn.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buf = new byte[16 * 1024];
                for (int n; (n = in.read(buf)) > 0; ) {
                    out.write(buf, 0, n);
                    if (out.size() > MAX_ICS) throw new java.io.IOException("calendar too large");
                }
                return out.toString("UTF-8");
            }
        } finally {
            conn.disconnect();
        }
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
