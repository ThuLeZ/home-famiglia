package com.cosyhome.tv.casa;

import com.cosyhome.tv.R;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * The server address and token, in the app's own storage (backups are off). They arrive typed on the TV, or as
 * config.json pushed by install.sh, which is read once and deleted.
 */
final class Config {
    static final String PUSHED = "casa.json";

    final String url;
    final String token;
    /** Entità che il telecomando può comandare (le stesse esposte a Jarvis). */
    final Set<String> control;
    /** Entità mostrate in sola lettura. */
    final Set<String> show;
    /** Agente di conversazione di Jarvis. */
    final String agent;
    /** Stanza (area di Home Assistant) di ogni entità, per la mappa. */
    final Map<String, String> rooms;

    Config(String url, String token) {
        this(url, token, new HashSet<>(), new HashSet<>(), "", new HashMap<>());
    }

    Config(String url, String token, Set<String> control, Set<String> show, String agent, Map<String, String> rooms) {
        this.url = url;
        this.token = token;
        this.control = control;
        this.show = show;
        this.agent = agent;
        this.rooms = rooms;
    }

    boolean complete() {
        return !url.isEmpty() && !token.isEmpty();
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("server", Context.MODE_PRIVATE);
    }

    static Config load(Context c) {
        SharedPreferences p = prefs(c);
        return new Config(p.getString("url", ""), p.getString("token", ""), set(p.getString("control", "[]")),
                set(p.getString("show", "[]")), p.getString("agent", ""),
                map(p.getString("rooms", "{}")));
    }

    private static Set<String> set(String json) {
        Set<String> out = new HashSet<>();
        try {
            JSONArray a = new JSONArray(json);
            for (int i = 0; i < a.length(); i++) out.add(a.optString(i));
        } catch (Exception ignored) {
        }
        return out;
    }

    private static Map<String, String> map(String json) {
        Map<String, String> out = new HashMap<>();
        try {
            JSONObject o = new JSONObject(json);
            for (Iterator<String> k = o.keys(); k.hasNext(); ) {
                String id = k.next();
                out.put(id, o.optString(id));
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    static void saveUrl(Context c, String url) {
        prefs(c).edit().putString("url", Ha.normalizeUrl(url)).apply();
    }

    static void saveToken(Context c, String token) {
        prefs(c).edit().putString("token", token == null ? "" : token.trim()).apply();
    }

    /** Takes a pushed config.json ({"url": ..., "token": ...}) if there is one, and deletes it. True when taken. */
    static boolean importPushed(Context c) {
        File dir = c.getExternalFilesDir(null);
        File f = dir == null ? null : new File(dir, PUSHED);
        if (f == null || !f.isFile()) return false;
        try {
            JSONObject o = new JSONObject(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
            if (o.has("url")) saveUrl(c, o.optString("url"));
            if (o.has("token")) saveToken(c, o.optString("token"));
            SharedPreferences.Editor ed = prefs(c).edit();
            if (o.has("control")) ed.putString("control", o.optJSONArray("control").toString());
            if (o.has("show")) ed.putString("show", o.optJSONArray("show").toString());
            if (o.has("agent")) ed.putString("agent", o.optString("agent"));
            if (o.optJSONObject("rooms") != null) ed.putString("rooms", o.optJSONObject("rooms").toString());
            ed.apply();
            return true;
        } catch (Exception e) {
            return false;
        } finally {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        }
    }
}
