package com.cosyhome.tv;

import android.content.Context;
import android.content.SharedPreferences;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * The children's profile, for one TV: only the apps a parent picked, the TV channels and HDMI inputs
 * only if allowed, Personalizza and the TV's settings behind a PIN, and a bedtime after which the Home
 * shows only the clock until seven in the morning. It shapes the Home; it is not a lock on the TV
 * itself, which can still open apps by voice or the remote's app buttons.
 */
final class Kids {

    private static final String PREFS = "kids";
    /** Bedtime ends at 07:00. */
    static final int MORNING = 7 * 60;

    private Kids() {
    }

    static boolean on(Context ctx) {
        return prefs(ctx).getBoolean("on", false);
    }

    static void turnOn(Context ctx, String pin) {
        prefs(ctx).edit().putBoolean("on", true).putString("pin", hash(pin)).apply();
    }

    static void turnOff(Context ctx) {
        prefs(ctx).edit().putBoolean("on", false).apply();
    }

    static void setPin(Context ctx, String pin) {
        prefs(ctx).edit().putString("pin", hash(pin)).apply();
    }

    static boolean pinMatches(Context ctx, String pin) {
        return hash(pin).equals(prefs(ctx).getString("pin", ""));
    }

    /** The apps allowed, by package. */
    static Set<String> apps(Context ctx) {
        return new HashSet<>(prefs(ctx).getStringSet("apps", Collections.emptySet()));
    }

    static void setApps(Context ctx, Set<String> apps) {
        prefs(ctx).edit().putStringSet("apps", new HashSet<>(apps)).apply();
    }

    static boolean channels(Context ctx) {
        return prefs(ctx).getBoolean("channels", false);
    }

    static boolean inputs(Context ctx) {
        return prefs(ctx).getBoolean("inputs", false);
    }

    static void setChannels(Context ctx, boolean on) {
        prefs(ctx).edit().putBoolean("channels", on).apply();
    }

    static void setInputs(Context ctx, boolean on) {
        prefs(ctx).edit().putBoolean("inputs", on).apply();
    }

    /** Whether an app shows on this TV now: always without the profile, else only if allowed. */
    static boolean allows(Context ctx, String pkg) {
        return !on(ctx) || apps(ctx).contains(pkg);
    }

    /** Minutes after midnight at which bedtime starts, or -1 for none. */
    static int bedtime(Context ctx) {
        return prefs(ctx).getInt("bedtime", -1);
    }

    static void setBedtime(Context ctx, int minutes) {
        prefs(ctx).edit().putInt("bedtime", minutes).apply();
    }

    /** Whether it is between bedtime and seven in the morning, with the profile on. */
    static boolean sleeping(Context ctx, long now) {
        int bed = bedtime(ctx);
        if (!on(ctx) || bed < 0) return false;
        return sleeping(bed, minutes(now));
    }

    /** Bedtime from {@code bed} to 07:00, across midnight when bed is in the evening. */
    static boolean sleeping(int bed, int minute) {
        if (bed > MORNING) return minute >= bed || minute < MORNING;
        return minute >= bed && minute < MORNING;
    }

    private static int minutes(long now) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
    }

    /** The PIN is kept only as a hash: four digits are no secret, but no need to store them plainly. */
    private static String hash(String pin) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(("famiglia:" + pin).getBytes(StandardCharsets.UTF_8));
            StringBuilder b = new StringBuilder();
            for (byte x : d) b.append(String.format("%02x", x));
            return b.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
