package com.cosyhome.tv;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * Landscape photos for the screensaver from Wikimedia Commons' featured pictures, freely licensed,
 * at 4K (3840 pixels wide). The list is asked for once a day, a fresh handful each time; the photos
 * shown are kept on the TV, the last few dozen, so with the internet down the screensaver goes on
 * with the ones of the last list it already has. Each photo carries its title, author and licence, which the screensaver shows.
 */
final class WikiPhotos {

    private static final String TAG = "FamigliaWiki";
    private static final String PREFS = "wiki";
    private static final String API = "https://commons.wikimedia.org/w/api.php";
    /** Wikimedia asks every program to say who it is. */
    private static final String AGENT = "HomeFamigliaTV/1.0 (Android TV screensaver; low volume)";
    private static final String CATEGORY = "Category:Featured pictures of landscapes";
    private static final long REFRESH_MS = 20 * 3600_000L;
    private static final int WIDTH = 3840, KEEP_FILES = 40, PER_DAY = 30, MAX_BYTES = 20 * 1024 * 1024;

    static final class Photo {
        final String url, title, credit;

        Photo(String url, String title, String credit) {
            this.url = url;
            this.title = title;
            this.credit = credit;
        }

        /** "Title · Author · CC BY-SA 4.0", as small print under the photo. */
        String caption() {
            return credit.isEmpty() ? title : title + " · " + credit;
        }
    }

    private WikiPhotos() {
    }

    /** Today's photos, shuffled: from the last list if it is fresh, otherwise asked for. Off the main thread. */
    static List<Photo> today(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        List<Photo> out = parse(p.getString("list", "[]"));
        if (out.isEmpty() || System.currentTimeMillis() - p.getLong("at", 0) > REFRESH_MS) {
            try {
                List<Photo> fresh = ask();
                if (!fresh.isEmpty()) {
                    out = fresh;
                    p.edit().putString("list", toJson(fresh)).putLong("at", System.currentTimeMillis()).apply();
                }
            } catch (Exception e) {
                Log.w(TAG, "list: " + e);   // offline: the last list, and whatever is kept on the TV
            }
        }
        Collections.shuffle(out);
        return out;
    }

    /**
     * A page of the category from a random letter, so each day brings different photos. Only
     * landscape-shaped ones, wide enough for 4K: no panoramas, no portraits.
     */
    private static List<Photo> ask() throws Exception {
        char from = (char) ('A' + new Random().nextInt(26));
        String q = API + "?action=query&format=json&generator=categorymembers&gcmtype=file&gcmlimit=60"
                + "&gcmtitle=" + URLEncoder.encode(CATEGORY, "UTF-8")
                + "&gcmstartsortkeyprefix=" + from
                + "&prop=imageinfo&iiprop=url%7Csize%7Cextmetadata&iiurlwidth=" + WIDTH
                + "&iiextmetadatafilter=Artist%7CLicenseShortName%7CObjectName";
        JSONObject pages = new JSONObject(new String(get(q, 4 * 1024 * 1024), "UTF-8"))
                .optJSONObject("query");
        List<Photo> out = new ArrayList<>();
        if (pages == null || pages.optJSONObject("pages") == null) return out;
        pages = pages.getJSONObject("pages");
        for (java.util.Iterator<String> it = pages.keys(); it.hasNext(); ) {
            JSONObject page = pages.getJSONObject(it.next());
            JSONArray info = page.optJSONArray("imageinfo");
            if (info == null || info.length() == 0) continue;
            JSONObject ii = info.getJSONObject(0);
            int w = ii.optInt("width"), h = ii.optInt("height");
            if (w < WIDTH || h <= 0) continue;
            float ratio = w / (float) h;
            if (ratio < 1.3f || ratio > 2.1f) continue;
            String url = ii.optString("thumburl", "");
            if (!url.startsWith("https://")) continue;
            JSONObject meta = ii.optJSONObject("extmetadata");
            String title = text(meta, "ObjectName");
            if (title.isEmpty()) title = page.optString("title", "").replaceFirst("^File:", "").replaceFirst("\\.[A-Za-z]+$", "");
            String artist = text(meta, "Artist"), licence = text(meta, "LicenseShortName");
            String credit = artist.isEmpty() ? licence : licence.isEmpty() ? artist : artist + " · " + licence;
            out.add(new Photo(url, title, credit));
            if (out.size() >= PER_DAY) break;   // all of them fit in what the TV keeps: each is downloaded once
        }
        return out;
    }

    /** A metadata value as plain text: Commons gives the author as HTML, often a link. */
    private static String text(JSONObject meta, String key) {
        if (meta == null || meta.optJSONObject(key) == null) return "";
        String v = meta.optJSONObject(key).optString("value", "");
        v = android.text.Html.fromHtml(v, android.text.Html.FROM_HTML_MODE_LEGACY).toString();
        v = v.replaceAll("\\s+", " ").trim();
        return v.length() > 60 ? v.substring(0, 59) + "…" : v;
    }

    /** The photo, downloaded once and kept, decoded to the screen's size. Null when it can't be had. Off the main thread. */
    static Bitmap fetch(Context ctx, Photo photo, int w, int h) {
        File dir = new File(ctx.getCacheDir(), "wiki");
        File file = new File(dir, Integer.toHexString(photo.url.hashCode()) + ".jpg");
        try {
            if (!file.exists()) {
                if (!dir.isDirectory() && !dir.mkdirs()) return null;
                byte[] data = get(photo.url, MAX_BYTES);
                File tmp = new File(dir, file.getName() + ".part");
                try (FileOutputStream out = new FileOutputStream(tmp)) {
                    out.write(data);
                }
                if (!tmp.renameTo(file)) return null;
                trim(dir);
            }
            //noinspection ResultOfMethodCallIgnored
            file.setLastModified(System.currentTimeMillis());
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getPath(), o);
            o.inJustDecodeBounds = false;
            o.inSampleSize = 1;
            while (o.outWidth / (o.inSampleSize * 2) >= w && o.outHeight / (o.inSampleSize * 2) >= h) o.inSampleSize *= 2;
            return BitmapFactory.decodeFile(file.getPath(), o);
        } catch (Exception | OutOfMemoryError e) {
            Log.w(TAG, "photo: " + e);
            return null;
        }
    }

    /** Keeps the most recently shown few dozen. */
    private static void trim(File dir) {
        File[] files = dir.listFiles((d, n) -> n.endsWith(".jpg"));
        if (files == null || files.length <= KEEP_FILES) return;
        Arrays.sort(files, Comparator.comparingLong(File::lastModified));
        for (int i = 0; i < files.length - KEEP_FILES; i++) {
            //noinspection ResultOfMethodCallIgnored
            files[i].delete();
        }
    }

    private static byte[] get(String address, int max) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(address).openConnection();
        try {
            conn.setConnectTimeout(10_000);
            conn.setReadTimeout(30_000);
            conn.setRequestProperty("User-Agent", AGENT);
            if (conn.getResponseCode() != 200) throw new java.io.IOException("HTTP " + conn.getResponseCode());
            try (InputStream in = conn.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buf = new byte[64 * 1024];
                for (int n; (n = in.read(buf)) > 0; ) {
                    out.write(buf, 0, n);
                    if (out.size() > max) throw new java.io.IOException("too large");
                }
                return out.toByteArray();
            }
        } finally {
            conn.disconnect();
        }
    }

    private static String toJson(List<Photo> photos) {
        JSONArray a = new JSONArray();
        try {
            for (Photo p : photos) a.put(new JSONObject().put("url", p.url).put("title", p.title).put("credit", p.credit));
        } catch (org.json.JSONException ignored) {
        }
        return a.toString();
    }

    private static List<Photo> parse(String json) {
        List<Photo> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(json);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                out.add(new Photo(o.getString("url"), o.optString("title"), o.optString("credit")));
            }
        } catch (org.json.JSONException ignored) {
        }
        return out;
    }
}
