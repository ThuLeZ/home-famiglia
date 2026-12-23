package com.cosyhome.tv.camere;

import com.cosyhome.tv.R;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parti senza Android: lettura della configurazione, età delle foto Blink, testi. */
final class Camere {
    private Camere() { }

    static final class Telecamera {
        final String id;
        final String nome;
        /** Blink: foto salvata, aggiornata solo su richiesta (batteria). Le altre: fermo immagine aggiornato spesso. */
        final boolean blink;

        Telecamera(String id, String nome, boolean blink) {
            this.id = id;
            this.nome = nome;
            this.blink = blink;
        }
    }

    static final class Impostazioni {
        final String url;
        final String token;
        final List<Telecamera> esterne;
        final List<Telecamera> interne;

        Impostazioni(String url, String token, List<Telecamera> esterne, List<Telecamera> interne) {
            this.url = url;
            this.token = token;
            this.esterne = esterne;
            this.interne = interne;
        }
    }

    /** {"url","token","esterne":[{"id","nome","blink"}],"interne":[...]}. Errore se manca qualcosa. */
    static Impostazioni leggi(String json) throws Exception {
        JSONObject o = new JSONObject(json);
        String url = o.getString("url").trim();
        while (url.endsWith("/")) url = url.substring(0, url.length() - 1);
        if (!url.startsWith("http://") && !url.startsWith("https://")) throw new IllegalArgumentException("url");
        String token = o.getString("token").trim();
        if (token.isEmpty()) throw new IllegalArgumentException("token");
        return new Impostazioni(url, token, elenco(o.optJSONArray("esterne")), elenco(o.optJSONArray("interne")));
    }

    private static List<Telecamera> elenco(JSONArray a) throws Exception {
        if (a == null) return Collections.emptyList();
        List<Telecamera> l = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject t = a.getJSONObject(i);
            String id = t.getString("id");
            if (!id.matches("camera\\.[a-z0-9_]+")) throw new IllegalArgumentException("id " + id);
            l.add(new Telecamera(id, t.optString("nome", id), t.optBoolean("blink", false)));
        }
        return l;
    }

    private static final Pattern TS = Pattern.compile("[?&]ts=(\\d{9,11})");

    /** Il momento della foto Blink, in millisecondi, dall'attributo "thumbnail" (…?ts=secondi…); 0 se non c'è. */
    static long scattoBlink(String thumbnail) {
        if (thumbnail == null) return 0;
        Matcher m = TS.matcher(thumbnail);
        return m.find() ? Long.parseLong(m.group(1)) * 1000L : 0;
    }

    /** "foto di oggi alle 14:05", "foto di ieri alle 9:30", "foto del 12/08/2026". */
    static String etaFoto(long scatto, long adesso) {
        if (scatto <= 0) return "foto salvata, data sconosciuta";
        String giorno = new SimpleDateFormat("yyyyMMdd", Locale.ITALY).format(new Date(scatto));
        String oggi = new SimpleDateFormat("yyyyMMdd", Locale.ITALY).format(new Date(adesso));
        String ieri = new SimpleDateFormat("yyyyMMdd", Locale.ITALY).format(new Date(adesso - 86_400_000L));
        String ora = new SimpleDateFormat("H:mm", Locale.ITALY).format(new Date(scatto));
        if (giorno.equals(oggi)) return "foto di oggi alle " + ora;
        if (giorno.equals(ieri)) return "foto di ieri alle " + ora;
        return "foto del " + new SimpleDateFormat("d/MM/yyyy", Locale.ITALY).format(new Date(scatto));
    }

    /** Quante colonne per n riquadri: 2 fino a 4, poi 3. */
    static int colonne(int n) {
        return n <= 4 ? 2 : 3;
    }

    /** Il fattore di riduzione (potenza di 2) per decodificare una foto larga w in circa target pixel. */
    static int riduzione(int w, int target) {
        int s = 1;
        while (target > 0 && w / (s * 2) >= target) s *= 2;
        return s;
    }
}
