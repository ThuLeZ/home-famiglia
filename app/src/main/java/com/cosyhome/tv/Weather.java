package com.cosyhome.tv;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Current temperature and conditions from Open-Meteo (free, no key). The last reading is kept
 * so the clock has something to show straight after a restart, before the network is up.
 */
final class Weather {

    static final long REFRESH_MS = 30 * 60_000L;
    private static final String PREFS = "weather";

    private Weather() {
    }

    /** Show a cached reading only when it uses the requested temperature unit. */
    static String cached(Context ctx, boolean fahrenheit) {
        SharedPreferences prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return unitMatches(prefs, fahrenheit) ? prefs.getString("text", "") : "";
    }

    /** The family's choices, kept apart from the readings so forgetting a place keeps them. */
    private static final String CHOICES = "weather_choices";

    /** The temperature in °C at or below which it snows: from Personalizza, else cosy.properties. */
    static double snowThreshold(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(CHOICES, Context.MODE_PRIVATE);
        if (p.contains("snow")) return p.getFloat("snow", 0);
        try {
            return Double.parseDouble(ctx.getString(R.string.snow_at_or_below));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Whether the weather line is in °F: from Personalizza, else cosy.properties. */
    static boolean fahrenheit(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(CHOICES, Context.MODE_PRIVATE);
        String unit = p.getString("unit", ctx.getString(R.string.weather_temperature_unit));
        return "fahrenheit".equalsIgnoreCase(unit);
    }

    static boolean hasChoices(Context ctx) {
        return !ctx.getSharedPreferences(CHOICES, Context.MODE_PRIVATE).getAll().isEmpty();
    }

    static void setFahrenheit(Context ctx, boolean on) {
        ctx.getSharedPreferences(CHOICES, Context.MODE_PRIVATE).edit().putString("unit", on ? "fahrenheit" : "celsius").apply();
    }

    static void setSnowThreshold(Context ctx, double celsius) {
        ctx.getSharedPreferences(CHOICES, Context.MODE_PRIVATE).edit().putFloat("snow", (float) celsius).apply();
    }

    /** One day of the forecast. */
    static final class Day {
        final String date;   // yyyy-MM-dd, local to the place
        final int code, max, min;

        Day(String date, int code, int max, int min) {
            this.date = date;
            this.code = code;
            this.max = max;
            this.min = min;
        }
    }

    /** The forecast from the last reading, today first; empty until there is one. */
    static java.util.List<Day> days(Context ctx) {
        java.util.List<Day> out = new java.util.ArrayList<>();
        String json = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("daily", "");
        if (json.isEmpty()) return out;
        try {
            JSONObject d = new JSONObject(json);
            org.json.JSONArray time = d.getJSONArray("time"), code = d.getJSONArray("weather_code"),
                    max = d.getJSONArray("temperature_2m_max"), min = d.getJSONArray("temperature_2m_min");
            for (int i = 0; i < time.length(); i++) {
                out.add(new Day(time.getString(i), code.optInt(i), (int) Math.round(max.optDouble(i)),
                        (int) Math.round(min.optDouble(i))));
            }
        } catch (org.json.JSONException ignored) {
            // An old or odd reply: no forecast row until the next one.
        }
        return out;
    }

    /** The icon for a WMO weather code. */
    static int icon(int code) {
        if (code <= 1) return R.drawable.ic_w_sun;
        if (code == 2) return R.drawable.ic_w_partly;
        if (code == 3) return R.drawable.ic_w_cloud;
        if (code == 45 || code == 48) return R.drawable.ic_w_fog;
        if ((code >= 71 && code <= 77) || code == 85 || code == 86) return R.drawable.ic_w_snow;
        if (code >= 95) return R.drawable.ic_w_storm;
        return R.drawable.ic_w_rain;
    }

    /** Forgets the last reading: it was for another place. */
    static void forget(Context ctx) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply();
    }

    /** How long until the last reading is due for a refresh: 0 when it already is, or uses another unit. */
    static long untilStale(Context ctx, boolean fahrenheit) {
        SharedPreferences prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (!unitMatches(prefs, fahrenheit)) return 0;
        long age = System.currentTimeMillis() - prefs.getLong("at", 0);
        return age < 0 ? 0 : Math.max(0, REFRESH_MS - age);
    }

    private static boolean unitMatches(SharedPreferences prefs, boolean fahrenheit) {
        // Old readings were Celsius and had no unit stored. Switching units forces a fresh fetch.
        return prefs.getString("unit", "celsius").equals(fahrenheit ? "fahrenheit" : "celsius");
    }

    /** The WMO code of the last reading, or -1 before the first one. */
    static int code(Context ctx) {
        SharedPreferences prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return prefs.contains("code") ? prefs.getInt("code", 0) : -1;
    }

    /** What is falling outside, from the last reading: clear until there is one. */
    static Season.Fx fx(Context ctx, double snowAtOrBelow) {
        SharedPreferences prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (!prefs.contains("temp")) return Season.Fx.CLEAR;
        double temp = prefs.getFloat("temp", 20f);
        // The reading is stored in the weather line's unit; the snow threshold is always Celsius.
        if ("fahrenheit".equals(prefs.getString("unit", "celsius"))) temp = (temp - 32) * 5 / 9;
        return Season.fx(temp, prefs.getInt("code", 0), snowAtOrBelow);
    }

    /** Fetches on a background thread; {@code done} runs on the main thread, only on success. */
    static void fetch(Context ctx, double lat, double lon, boolean fahrenheit, Consumer<String> done) {
        Context app = ctx.getApplicationContext();
        Handler main = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                // Two decimal places, about a kilometre: close enough for the weather.
                URL url = new URL(String.format(Locale.ROOT,
                        "https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f"
                                + "&current=temperature_2m,weather_code&timezone=auto"
                                + "&daily=weather_code,temperature_2m_max,temperature_2m_min&forecast_days=5"
                                + (fahrenheit ? "&temperature_unit=fahrenheit" : ""), lat, lon));
                conn = (HttpURLConnection) url.openConnection();
                conn.setConnectTimeout(10_000);
                conn.setReadTimeout(10_000);
                if (conn.getResponseCode() != 200) return;
                JSONObject reply = new JSONObject(read(conn.getInputStream()));
                JSONObject current = reply.getJSONObject("current");
                JSONObject daily = reply.optJSONObject("daily");
                double temp = current.getDouble("temperature_2m");
                int code = current.getInt("weather_code");
                String text = Math.round(temp) + (fahrenheit ? "°F " : "°C ") + describe(code);
                SharedPreferences.Editor e = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
                e.putFloat("temp", (float) temp).putInt("code", code).putString("text", text).putString("unit", fahrenheit ? "fahrenheit" : "celsius")
                        .putLong("at", System.currentTimeMillis())
                        .putString("daily", daily == null ? "" : daily.toString()).apply();
                main.post(() -> done.accept(text));
            } catch (Exception ignored) {
                // Offline or a bad reply: keep showing the last reading and try again next time.
            } finally {
                if (conn != null) conn.disconnect();
            }
        }, "weather").start();
    }

    private static String read(InputStream in) throws java.io.IOException {
        try (InputStream is = in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) > 0) out.write(buf, 0, n);
            return out.toString("UTF-8");
        }
    }

    /** WMO weather interpretation codes, as Open-Meteo documents them. */
    static String describe(int code) {
        switch (code) {
            case 0: return "Sereno";
            case 1: return "Quasi sereno";
            case 2: return "Poco nuvoloso";
            case 3: return "Coperto";
            case 45: case 48: return "Nebbia";
            case 51: case 53: case 55: return "Pioviggine";
            case 56: case 57: return "Pioviggine gelata";
            case 61: return "Pioggia leggera";
            case 63: return "Pioggia";
            case 65: return "Pioggia forte";
            case 66: case 67: return "Pioggia gelata";
            case 71: case 73: case 75: case 77: return "Neve";
            case 80: case 81: case 82: return "Rovesci";
            case 85: case 86: return "Rovesci di neve";
            case 95: return "Temporale";
            case 96: case 99: return "Temporale con grandine";
            default: return "";
        }
    }
}
