package com.cosyhome.tv;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * The settings the whole house shares through the NAS, in impostazioni.json next to the recent-*.json
 * files: the favourites and their order, the rows, the place, the landscape and the screensaver.
 * Set them on one TV and the others follow at their next visit to the NAS; the newest change wins.
 * Each TV keeps its own HDMI names, its NAS details and its children's profile.
 */
final class SharedSettings {

    static final String FILE = "impostazioni.json";
    private static final String PREFS = "shared";

    private SharedSettings() {
    }

    /** Whether this TV shares its settings (Condivisione tra le TV), on by default. */
    static boolean on(Context ctx) {
        return prefs(ctx).getBoolean("on", true);
    }

    static void setOn(Context ctx, boolean on) {
        prefs(ctx).edit().putBoolean("on", on).apply();
    }

    /** Called after a shared setting changes here, so the next visit to the NAS publishes it. */
    static void touched(Context ctx) {
        prefs(ctx).edit().putLong("local_at", System.currentTimeMillis()).apply();
    }

    /**
     * Brings this TV and the NAS together: publishes our settings if they are the newest, or takes the
     * NAS's if those are. Returns the JSON to write to the NAS, or null; {@code remote} is what the NAS
     * has (null if nothing). Sets {@link #appliedChanges} when the NAS's settings were taken.
     */
    static String reconcile(Context ctx, String remote, String tv) {
        if (!on(ctx)) return null;
        SharedPreferences p = prefs(ctx);
        long local = p.getLong("local_at", 0), seen = p.getLong("seen_at", 0);
        JSONObject r = null;
        long remoteAt = 0;
        if (remote != null) {
            try {
                r = new JSONObject(remote);
                remoteAt = r.optLong("updated", 0);
            } catch (JSONException ignored) {
                // A broken file: ours replaces it.
            }
        }
        if (r != null && remoteAt > local && remoteAt > seen) {
            apply(ctx, r);
            p.edit().putLong("seen_at", remoteAt).putLong("local_at", remoteAt).apply();
            appliedChanges = true;
            return null;
        }
        if (local > remoteAt && local > p.getLong("sent_at", 0)) {
            p.edit().putLong("sent_at", local).apply();
            return snapshot(ctx, local, tv).toString();
        }
        return null;
    }

    /** Whether a change made here is still to be published. */
    static boolean pending(Context ctx) {
        SharedPreferences p = prefs(ctx);
        return on(ctx) && p.getLong("local_at", 0) > p.getLong("sent_at", 0);
    }

    /** Set when settings from another TV were just applied; the Home reloads and clears it. */
    static volatile boolean appliedChanges;

    private static JSONObject snapshot(Context ctx, long at, String tv) {
        try {
            SharedPreferences home = ctx.getSharedPreferences("home", Context.MODE_PRIVATE);
            JSONObject o = new JSONObject().put("version", 1).put("updated", at).put("by", tv);
            if (home.contains("dock")) o.put("dock", home.getString("dock", ""));
            if (home.contains("rows")) o.put("rows", home.getString("rows", ""));
            Place place = Place.current(ctx);
            if (place != null) {
                o.put("place", new JSONObject().put("name", place.name).put("lat", place.lat).put("lon", place.lon));
            }
            o.put("land", Terrain.choice(ctx));
            o.put("screensaver", Dream.mode(ctx));
            if (Weather.hasChoices(ctx)) {
                o.put("weather", new JSONObject().put("unit", Weather.fahrenheit(ctx) ? "fahrenheit" : "celsius")
                        .put("snow", Weather.snowThreshold(ctx)));
            }
            return o;
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void apply(Context ctx, JSONObject o) {
        SharedPreferences.Editor home = ctx.getSharedPreferences("home", Context.MODE_PRIVATE).edit();
        if (o.has("dock")) home.putString("dock", o.optString("dock", ""));
        if (o.has("rows")) home.putString("rows", o.optString("rows", ""));
        home.apply();
        JSONObject place = o.optJSONObject("place");
        if (place != null && place.has("lat") && place.has("lon")) {
            Place now = Place.current(ctx);
            Place next = new Place(place.optString("name", ""), place.optDouble("lat"), place.optDouble("lon"));
            if (now == null || Math.abs(now.lat - next.lat) > 1e-4 || Math.abs(now.lon - next.lon) > 1e-4) {
                Place.save(ctx, next);
                Weather.forget(ctx);
            }
        }
        if (o.has("land")) Terrain.choose(ctx, o.optString("land", "auto"));
        if (o.has("screensaver")) Dream.setMode(ctx, o.optString("screensaver", Dream.LANDSCAPE));
        JSONObject weather = o.optJSONObject("weather");
        if (weather != null) {
            if (weather.has("unit")) Weather.setFahrenheit(ctx, "fahrenheit".equals(weather.optString("unit")));
            if (weather.has("snow")) Weather.setSnowThreshold(ctx, weather.optDouble("snow", 0));
        }
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
