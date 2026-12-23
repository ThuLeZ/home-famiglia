package com.cosyhome.tv.camere;

import com.cosyhome.tv.R;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * Indirizzo di Home Assistant, token dell'utente TV ed elenco delle telecamere, nella memoria dell'app (backup spenti).
 * Arriva come config.json scritto via ADB dal ConfigProvider, controllato, salvato e cancellato.
 */
final class Config {
    static final String PUSHED = "camere.json";

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("telecamere", Context.MODE_PRIVATE);
    }

    /** La configurazione salvata, o null se manca o non è valida. */
    static Camere.Impostazioni load(Context c) {
        try {
            return Camere.leggi(prefs(c).getString("json", ""));
        } catch (Exception e) {
            return null;
        }
    }

    /** Prende il config.json scritto via ADB, se è valido lo salva; in ogni caso lo cancella. */
    static boolean importPushed(Context c) {
        File dir = c.getExternalFilesDir(null);
        File f = dir == null ? null : new File(dir, PUSHED);
        if (f == null || !f.isFile()) return false;
        try {
            String json = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
            Camere.leggi(json);
            prefs(c).edit().putString("json", json).apply();
            return true;
        } catch (Exception e) {
            return false;
        } finally {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        }
    }
}
