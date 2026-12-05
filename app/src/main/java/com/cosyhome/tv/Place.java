package com.cosyhome.tv;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Where the TV is: chosen on the TV in Personalizza → Posizione, by searching for the town; until
 * then the place built in from cosy.properties. It drives the weather, sunrise and sunset, and the
 * landscape. So one APK fits every TV.
 */
final class Place {

    private static final String PREFS = "place";

    final String name;
    final double lat, lon;

    Place(String name, double lat, double lon) {
        this.name = name;
        this.lat = lat;
        this.lon = lon;
    }

    /** The place set on the TV, else the built-in one, else null. */
    static Place current(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (p.contains("lat")) {
            return new Place(p.getString("name", ""), Double.longBitsToDouble(p.getLong("lat", 0)),
                    Double.longBitsToDouble(p.getLong("lon", 0)));
        }
        try {
            return new Place(ctx.getString(R.string.location_name),
                    Double.parseDouble(ctx.getString(R.string.location_latitude)),
                    Double.parseDouble(ctx.getString(R.string.location_longitude)));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static void save(Context ctx, Place place) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("name", place.name)
                .putLong("lat", Double.doubleToLongBits(place.lat)).putLong("lon", Double.doubleToLongBits(place.lon))
                .apply();
    }

    /** A search result: the place, and how to tell it apart from others of the same name. */
    static final class Found {
        final Place place;
        final String where;

        Found(Place place, String where) {
            this.place = place;
            this.where = where;
        }
    }

    /** Towns matching the name, best first, from Open-Meteo's geocoding (no account). Off the main thread. */
    static List<Found> search(String query) throws Exception {
        URL url = new URL("https://geocoding-api.open-meteo.com/v1/search?count=8&language=it&format=json&name="
                + URLEncoder.encode(query.trim(), "UTF-8"));
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        try {
            conn.setConnectTimeout(10_000);
            conn.setReadTimeout(10_000);
            if (conn.getResponseCode() != 200) throw new java.io.IOException("HTTP " + conn.getResponseCode());
            JSONArray results = new JSONObject(read(conn.getInputStream())).optJSONArray("results");
            List<Found> out = new ArrayList<>();
            if (results == null) return out;
            for (int i = 0; i < results.length(); i++) {
                JSONObject r = results.getJSONObject(i);
                String name = r.optString("name", "");
                StringBuilder where = new StringBuilder();
                for (String k : new String[]{"admin1", "country"}) {
                    String v = r.optString(k, "");
                    if (!v.isEmpty() && where.indexOf(v) < 0) {
                        if (where.length() > 0) where.append(", ");
                        where.append(v);
                    }
                }
                out.add(new Found(new Place(name, r.getDouble("latitude"), r.getDouble("longitude")), where.toString()));
            }
            return out;
        } finally {
            conn.disconnect();
        }
    }

    @Override
    public String toString() {
        return String.format(Locale.ROOT, "%s (%.2f, %.2f)", name, lat, lon);
    }

    private static String read(InputStream in) throws java.io.IOException {
        try (InputStream is = in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            for (int n; (n = is.read(buf)) > 0; ) out.write(buf, 0, n);
            return out.toString("UTF-8");
        }
    }
}
