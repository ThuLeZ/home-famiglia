package com.cosyhome.tv;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.util.Log;

/**
 * Jarvis Casa, the app with the house's floor plan, lights and the Jarvis assistant, is its own app; the
 * Casa row shows a card with what it says about the house, and OK opens it. The numbers come from Jarvis's
 * read-only provider, which answers only apps signed with the same key, so the Home Assistant token never
 * leaves Jarvis. Kept in prefs so the card shows straight away, and refreshed off the main thread.
 */
final class Jarvis {

    /** Casa è una pagina della Home: il riassunto arriva dal suo provider, nella stessa app. */
    private static Uri summary(Context ctx) {
        return Uri.parse("content://" + ctx.getPackageName() + ".riepilogo");
    }
    private static final String TAG = "FamigliaJarvis", PREFS = "jarvis";

    /** What the card shows. state is "ok" when Jarvis reached Home Assistant. */
    static final class Summary {
        final String state, temperature, solar, battery, power;
        final int lights, windows;

        Summary(String state, String temperature, int lights, int windows, String solar, String battery, String power) {
            this.power = power;
            this.state = state;
            this.temperature = temperature;
            this.lights = lights;
            this.windows = windows;
            this.solar = solar;
            this.battery = battery;
        }

        boolean ok() {
            return "ok".equals(state);
        }
    }

    private Jarvis() {
    }

    static Intent launch(Context ctx) {
        return new Intent(ctx, com.cosyhome.tv.casa.MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION);
    }

    static boolean installed(Context ctx) {
        return true;
    }

    /** The last summary, or null before the first one. */
    static Summary cached(Context ctx) {
        SharedPreferences p = prefs(ctx);
        if (!p.contains("state")) return null;
        return new Summary(p.getString("state", ""), p.getString("temperature", ""), p.getInt("lights", 0),
                p.getInt("windows", 0), p.getString("solar", ""), p.getString("battery", ""), p.getString("power", ""));
    }

    /** Asks Jarvis for the summary; true when it changed. Off the main thread: Jarvis may call Home Assistant. */
    static boolean refresh(Context ctx) {
        if (!installed(ctx)) return false;
        try (Cursor c = ctx.getContentResolver().query(summary(ctx), null, null, null, null)) {
            if (c == null || !c.moveToFirst()) return false;
            String state = text(c, "stato"), temperature = text(c, "temperatura"), solar = text(c, "solare"),
                    battery = text(c, "batteria"), power = text(c, "consumo");
            int lights = number(c, "luci"), windows = number(c, "finestre");
            SharedPreferences p = prefs(ctx);
            boolean changed = !state.equals(p.getString("state", null)) || !temperature.equals(p.getString("temperature", ""))
                    || lights != p.getInt("lights", -1) || windows != p.getInt("windows", -1)
                    || !solar.equals(p.getString("solar", "")) || !battery.equals(p.getString("battery", "")) || !power.equals(p.getString("power", ""));
            if (changed) {
                p.edit().putString("state", state).putString("temperature", temperature).putInt("lights", lights)
                        .putInt("windows", windows).putString("solar", solar).putString("battery", battery).putString("power", power).apply();
            }
            return changed;
        } catch (RuntimeException e) {
            // An older Jarvis without the provider, or one that refused: the card just opens the app.
            Log.w(TAG, "no summary from Jarvis: " + e);
            return false;
        }
    }

    private static String text(Cursor c, String column) {
        int i = c.getColumnIndex(column);
        String s = i < 0 ? null : c.getString(i);
        return s == null ? "" : s;
    }

    private static int number(Cursor c, String column) {
        int i = c.getColumnIndex(column);
        return i < 0 ? 0 : c.getInt(i);
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
