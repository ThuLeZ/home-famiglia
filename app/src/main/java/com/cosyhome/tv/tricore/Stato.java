package com.cosyhome.tv.tricore;

import com.cosyhome.tv.R;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * «Il mio stato»: le righe della pagina dai dati di TriCore (/api/status/feed.json). Un valore che manca è «n/d»,
 * mai stimato. Nessun tipo Android: i test JVM la coprono.
 */
final class Stato {
    static final class Riga {
        final String sezione;
        final String nome;
        final String valore;

        Riga(String sezione, String nome, String valore) {
            this.sezione = sezione;
            this.nome = nome;
            this.valore = valore;
        }
    }

    private Stato() {
    }

    /**
     * Dal link copiato in TriCore (https://host/tv#CODICE, o il vecchio https://host/api/status/feed.json?t=CODICE)
     * l'indirizzo dei dati e il codice, che va nell'intestazione X-Status-Token e non nell'indirizzo. Null se non è
     * un link https con un codice valido.
     */
    static String[] collegamento(String link) {
        if (link == null) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("^(https://[^/?#\\s]+)/(?:tv#|api/status/feed\\.json\\?t=)([a-f0-9]{48})$")
                .matcher(link.trim());
        if (!m.matches()) return null;
        return new String[]{m.group(1) + "/api/status/feed.json", m.group(2)};
    }

    static List<Riga> righe(String json) throws JSONException {
        JSONObject o = new JSONObject(json);
        List<Riga> out = new ArrayList<>();
        JSONObject r = o.optJSONObject("recovery");
        if (r == null) r = new JSONObject();
        String sem = r.isNull("semaphore") ? "" : " · " + semaforo(r.optString("semaphore"));
        out.add(new Riga("Recupero di oggi", "Recupero", n(r, "score", " %") + (n(r, "score", "").equals("n/d") ? "" : sem)));
        String hrv = n(r, "hrv", " ms");
        String base = n(r, "baselineHrv", " ms");
        out.add(new Riga("Recupero di oggi", "HRV", base.equals("n/d") ? hrv : hrv + "  (base " + base + ")"));
        out.add(new Riga("Recupero di oggi", "FC a riposo", n(r, "restingHr", " bpm")));
        String sonno = n(r, "sleepHours", " h");
        String perf = n(r, "sleepPerformance", " %");
        out.add(new Riga("Recupero di oggi", "Sonno", perf.equals("n/d") ? sonno : sonno + " · " + perf));

        JSONObject l = o.optJSONObject("load");
        if (l == null) l = new JSONObject();
        out.add(new Riga("Forma", "Forma (TSB)", n(l, "tsb", "")));
        out.add(new Riga("Forma", "Fitness (CTL)", n(l, "ctl", "")));
        out.add(new Riga("Forma", "Fatica (ATL)", n(l, "atl", "")));

        JSONObject g = o.optJSONObject("race");
        if (g != null && !g.isNull("daysTo")) {
            String nome = g.isNull("name") ? "Gara" : g.optString("name", "Gara");
            out.add(new Riga("Gara", nome, g.optInt("daysTo") + " giorni"));
        }
        sedute(out, "Oggi", o.optJSONArray("today"));
        sedute(out, "Domani", o.optJSONArray("tomorrow"));
        return out;
    }

    /**
     * I livelli che riempiono il corpo, da 0 a 1 (NaN se TriCore non ha il dato): la testa è il sonno, il busto il
     * recupero, le braccia l'HRV rispetto alla base, le gambe la forma (TSB). Con il testo da mostrare accanto.
     */
    static final class Livelli {
        final double sonno, recupero, hrv, forma;
        final String testoSonno, testoRecupero, testoHrv, testoForma, semaforo;

        Livelli(double sonno, double recupero, double hrv, double forma, String testoSonno, String testoRecupero,
                String testoHrv, String testoForma, String semaforo) {
            this.sonno = sonno;
            this.recupero = recupero;
            this.hrv = hrv;
            this.forma = forma;
            this.testoSonno = testoSonno;
            this.testoRecupero = testoRecupero;
            this.testoHrv = testoHrv;
            this.testoForma = testoForma;
            this.semaforo = semaforo;
        }
    }

    static Livelli livelli(String json) throws JSONException {
        JSONObject o = new JSONObject(json);
        JSONObject r = o.optJSONObject("recovery");
        if (r == null) r = new JSONObject();
        JSONObject l = o.optJSONObject("load");
        if (l == null) l = new JSONObject();
        double perf = d(r, "sleepPerformance"), score = d(r, "score"), hrv = d(r, "hrv"), base = d(r, "baselineHrv");
        double tsb = d(l, "tsb");
        double rapporto = Double.isNaN(hrv) || Double.isNaN(base) || base <= 0 ? Double.NaN : hrv / base;
        return new Livelli(
                quota(perf / 100.0),
                quota(score / 100.0),
                // 70% della base: vuoto; 130%: pieno; alla base è a metà.
                quota((rapporto - 0.7) / 0.6),
                // TSB da -30 (molto stanco) a +25 (fresco).
                quota((tsb + 30) / 55.0),
                n(r, "sleepPerformance", " %"),
                n(r, "score", " %"),
                n(r, "hrv", " ms"),
                n(l, "tsb", ""),
                r.isNull("semaphore") ? "" : r.optString("semaphore", ""));
    }

    private static double d(JSONObject o, String k) {
        return !o.has(k) || o.isNull(k) ? Double.NaN : o.optDouble(k, Double.NaN);
    }

    static double quota(double v) {
        return Double.isNaN(v) ? Double.NaN : Math.max(0, Math.min(1, v));
    }

    private static void sedute(List<Riga> out, String sezione, JSONArray a) {
        if (a == null || a.length() == 0) {
            out.add(new Riga(sezione, "Nessuna seduta in programma", ""));
            return;
        }
        for (int i = 0; i < a.length(); i++) {
            JSONObject s = a.optJSONObject(i);
            if (s == null) continue;
            String durata = s.isNull("durationMin") ? "" : s.optInt("durationMin") + " min";
            String fatta = s.optBoolean("done") ? "Fatta · " : "";
            out.add(new Riga(sezione, disciplina(s.optString("discipline")) + s.optString("title"), fatta + durata));
        }
    }

    private static String n(JSONObject o, String key, String unit) {
        if (!o.has(key) || o.isNull(key)) return "n/d";
        double v = o.optDouble(key, Double.NaN);
        if (Double.isNaN(v)) return "n/d";
        double r = Math.round(v * 10) / 10.0;
        return (r == Math.rint(r) ? String.valueOf((long) r) : String.format(java.util.Locale.ROOT, "%.1f", r)) + unit;
    }

    private static String semaforo(String s) {
        switch (s) {
            case "VERDE": return "verde";
            case "GIALLO": return "giallo";
            case "ROSSO": return "rosso";
            default: return s.toLowerCase();
        }
    }

    private static String disciplina(String d) {
        switch (d) {
            case "bike": return "Bici · ";
            case "run": return "Corsa · ";
            case "swim": return "Nuoto · ";
            case "strength": return "Forza · ";
            default: return "";
        }
    }
}
