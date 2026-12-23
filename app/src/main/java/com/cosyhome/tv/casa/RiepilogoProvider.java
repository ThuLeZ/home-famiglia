package com.cosyhome.tv.casa;

import com.cosyhome.tv.R;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;

import org.json.JSONException;

/**
 * Il riassunto della casa per Home Famiglia (content://casa.jarvis.tv.riepilogo): una riga con stato,
 * temperatura, luci, finestre, solare e batteria. Solo lettura, e solo per le app firmate con la stessa chiave
 * di Jarvis; il token resta qui dentro. Legge Home Assistant al più una volta al minuto.
 */
public class RiepilogoProvider extends ContentProvider {
    static final String[] COLONNE = {"stato", "temperatura", "luci", "finestre", "solare", "batteria", "aggiornato", "consumo"};
    private static final long OGNI_MS = 60_000;
    private static Object[] ultima;
    private static long quando;
    private static int versioneUltima = -1;

    @Override
    public Cursor query(Uri uri, String[] p, String s, String[] a, String o) {
        String chi = getCallingPackage();
        PackageManager pm = getContext().getPackageManager();
        if (chi == null || pm.checkSignatures(getContext().getPackageName(), chi) != PackageManager.SIGNATURE_MATCH) {
            throw new SecurityException("Riepilogo solo per le app di casa");
        }
        MatrixCursor c = new MatrixCursor(COLONNE);
        c.addRow(riga());
        return c;
    }

    private synchronized Object[] riga() {
        long ora = System.currentTimeMillis();
        Pianta.carica(getContext());
        if (ultima != null && ora - quando < OGNI_MS && versioneUltima == Pianta.versione) return ultima;
        versioneUltima = Pianta.versione;
        Config cfg = Config.load(getContext());
        Object[] r;
        if (!cfg.complete()) {
            r = new Object[]{"da configurare", "", 0, 0, "", "", ora, ""};
        } else {
            HaClient.Reply rep = new HaClient(cfg.url, cfg.token).get("/api/states");
            Riepilogo x = null;
            if (rep.ok()) {
                try {
                    x = Riepilogo.di(Casa.filtra(rep.body, cfg.control, cfg.show), cfg.rooms);
                } catch (JSONException ignored) {
                }
            }
            r = x == null ? new Object[]{"non raggiungibile", "", 0, 0, "", "", ora, ""}
                    : new Object[]{"ok", x.temperatura, x.luci, x.finestre, x.solare, x.batteria, ora, x.consumo};
        }
        ultima = r;
        quando = ora;
        return r;
    }

    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int update(Uri uri, ContentValues v, String s, String[] a) { return 0; }
    @Override public int delete(Uri uri, String s, String[] a) { return 0; }
}
