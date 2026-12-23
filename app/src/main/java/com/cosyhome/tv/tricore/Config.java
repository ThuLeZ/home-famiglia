package com.cosyhome.tv.tricore;

import com.cosyhome.tv.R;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * Il link segreto di TriCore per lo stato, nella memoria dell'app (backup spenti). Arriva come config.json scritto
 * via ADB dal ConfigProvider, letto una volta e cancellato. Solo indirizzi https.
 */
final class Config {
    static final String PUSHED = "tricore.json";

    final String statusUrl;

    private Config(String statusUrl) {
        this.statusUrl = statusUrl;
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("tricore", Context.MODE_PRIVATE);
    }

    static Config load(Context c) {
        return new Config(prefs(c).getString("status_url", ""));
    }

    /** Prende il config.json scritto via ADB ({"status_url": "https://..."}), se c'è, e lo cancella. */
    static boolean importPushed(Context c) {
        File dir = c.getExternalFilesDir(null);
        File f = dir == null ? null : new File(dir, PUSHED);
        if (f == null || !f.isFile()) return false;
        try {
            JSONObject o = new JSONObject(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
            String u = o.optString("status_url").trim();
            prefs(c).edit().putString("status_url", u.startsWith("https://") ? u : "").apply();
            return true;
        } catch (Exception e) {
            return false;
        } finally {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        }
    }
}
