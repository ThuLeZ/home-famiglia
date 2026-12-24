package com.cosyhome.tv.casa;

import com.cosyhome.tv.R;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * La mappa della casa: piani, stanze, muri e arredi (coordinate nei pixel delle piantine, scalate dalla vista), il
 * riassunto di ogni stanza dagli stati di Home Assistant e lo spostamento con le frecce.
 * La pianta vera non è nel codice: arriva sulla TV con adb come pianta.json (vedi {@link #leggi}) e resta lì, come il
 * token. Senza, la pagina Casa mostra solo le righe di Home Assistant.
 */
final class Pianta {
    static final class Stanza {
        /** Area di Home Assistant; null per i passaggi (disimpegno), che non si selezionano. */
        final String area;
        final String nome;
        final float x1, y1, x2, y2;
        /** Esterno: disegnato tratteggiato, fuori dalla pianta. */
        final boolean fuori;

        Stanza(String area, String nome, float x1, float y1, float x2, float y2, boolean fuori) {
            this.area = area;
            this.nome = nome;
            this.x1 = x1;
            this.y1 = y1;
            this.x2 = x2;
            this.y2 = y2;
            this.fuori = fuori;
        }

        float cx() {
            return (x1 + x2) / 2f;
        }

        float cy() {
            return (y1 + y2) / 2f;
        }
    }

    static final class Piano {
        final String nome;
        final List<Stanza> stanze;
        /** Rettangoli x1,y1,x2,y2 di seguito, nelle coordinate delle stanze. */
        final int[] muri, arredi;

        Piano(String nome, List<Stanza> stanze) {
            this(nome, stanze, new int[0], new int[0]);
        }

        Piano(String nome, List<Stanza> stanze, int[] muri, int[] arredi) {
            this.nome = nome;
            this.stanze = stanze;
            this.muri = muri;
            this.arredi = arredi;
        }

        Stanza stanza(String area) {
            for (Stanza s : stanze) if (s.area != null && s.area.equals(area)) return s;
            return null;
        }

        String prima() {
            for (Stanza s : stanze) if (s.area != null) return s.area;
            return null;
        }
    }

    /** Il riassunto disegnato nella stanza. */
    static final class Riassunto {
        final List<String> righe = new ArrayList<>();
        /** Almeno una luce accesa: la stanza si colora. */
        boolean accesa;
        /** Una finestra aperta: bordo rosso. */
        boolean allarme;
    }

    /** I piani di questa casa; vuoto finché la pianta non è arrivata. */
    static volatile List<Piano> PIANI = Collections.emptyList();
    /** I valori dell'energia in alto e nel riquadro della Home: id di Home Assistant, nome e ruolo. */
    static volatile List<String[]> ENERGIA = Collections.emptyList();
    /** I nomi delle aree come li chiama Home Assistant (area → nome): vincono su quelli della pianta. */
    static volatile Map<String, String> NOMI = Collections.emptyMap();
    static final String FILE = "pianta.json";
    /** Cresce a ogni pianta letta: chi ha conti fatti con quella vecchia li rifà. */
    static volatile int versione;

    /**
     * {"piani":[{"nome":..., "stanze":[{"area":..., "nome":..., "x1":..,"y1":..,"x2":..,"y2":.., "fuori":false}],
     * "muri":[...], "arredi":[...]}], "energia":[{"id":"sensor...", "nome":"Solare", "ruolo":"solare"}]}
     */
    static void leggi(String json) throws org.json.JSONException {
        org.json.JSONObject o = new org.json.JSONObject(json);
        List<Piano> piani = new ArrayList<>();
        org.json.JSONArray ps = o.optJSONArray("piani");
        for (int i = 0; ps != null && i < ps.length(); i++) {
            org.json.JSONObject pj = ps.getJSONObject(i);
            List<Stanza> stanze = new ArrayList<>();
            org.json.JSONArray ss = pj.getJSONArray("stanze");
            for (int k = 0; k < ss.length(); k++) {
                org.json.JSONObject s = ss.getJSONObject(k);
                stanze.add(new Stanza(s.isNull("area") ? null : s.optString("area", null), s.getString("nome"),
                        (float) s.getDouble("x1"), (float) s.getDouble("y1"), (float) s.getDouble("x2"),
                        (float) s.getDouble("y2"), s.optBoolean("fuori")));
            }
            piani.add(new Piano(pj.getString("nome"), Collections.unmodifiableList(stanze), interi(pj.optJSONArray("muri")),
                    interi(pj.optJSONArray("arredi"))));
        }
        List<String[]> energia = new ArrayList<>();
        org.json.JSONArray es = o.optJSONArray("energia");
        for (int i = 0; es != null && i < es.length(); i++) {
            org.json.JSONObject e = es.getJSONObject(i);
            energia.add(new String[]{e.getString("id"), e.getString("nome"), e.optString("ruolo")});
        }
        PIANI = Collections.unmodifiableList(piani);
        ENERGIA = Collections.unmodifiableList(energia);
        versione++;
    }

    private static int[] interi(org.json.JSONArray a) throws org.json.JSONException {
        if (a == null) return new int[0];
        int[] out = new int[a.length()];
        for (int i = 0; i < out.length; i++) out[i] = a.getInt(i);
        return out;
    }

    /** L'id del valore d'energia con quel ruolo ("solare", "batteria"), o "". */
    static String energia(String ruolo) {
        for (String[] e : ENERGIA) if (e[2].equals(ruolo)) return e[0];
        return "";
    }

    /** Carica la pianta dalla memoria dell'app, prendendo prima quella appena mandata con adb se c'è. */
    static synchronized void carica(android.content.Context c) {
        java.io.File dentro = new java.io.File(c.getFilesDir(), FILE);
        java.io.File dir = c.getExternalFilesDir(null);
        java.io.File arrivata = dir == null ? null : new java.io.File(dir, FILE);
        try {
            if (arrivata != null && arrivata.isFile()) {
                byte[] b = java.nio.file.Files.readAllBytes(arrivata.toPath());
                leggi(new String(b, java.nio.charset.StandardCharsets.UTF_8));
                java.nio.file.Files.write(dentro.toPath(), b);
            } else if (dentro.isFile() && PIANI.isEmpty()) {
                leggi(new String(java.nio.file.Files.readAllBytes(dentro.toPath()), java.nio.charset.StandardCharsets.UTF_8));
            }
        } catch (Exception e) {
            android.util.Log.w("CasaPianta", "pianta non valida: " + e);
        } finally {
            //noinspection ResultOfMethodCallIgnored
            if (arrivata != null) arrivata.delete();
        }
    }

    /** Il piano i, o uno vuoto se la pianta non c'è. */
    static Piano piano(int i) {
        List<Piano> p = PIANI;
        return p.isEmpty() ? new Piano("", Collections.emptyList()) : p.get(Math.max(0, Math.min(i, p.size() - 1)));
    }

    private Pianta() {
    }

    /** Il nome da mostrare per la stanza: quello di Home Assistant se c'è, se no quello della pianta. */
    static String nome(Stanza s) {
        String n = s.area == null ? null : NOMI.get(s.area);
        return n == null || n.trim().isEmpty() ? s.nome : n.trim();
    }

    /**
     * Le righe "area<TAB>nome" restituite dal modello {@link #MODELLO_NOMI}; le righe storte si saltano.
     */
    static Map<String, String> nomiAree(String testo) {
        Map<String, String> out = new java.util.HashMap<>();
        if (testo == null) return out;
        for (String riga : testo.split("\n")) {
            int t = riga.indexOf('\t');
            if (t <= 0) continue;
            String a = riga.substring(0, t).trim(), n = riga.substring(t + 1).trim();
            if (!a.isEmpty() && !n.isEmpty()) out.put(a, n);
        }
        return out;
    }

    /** Modello per POST /api/template: un'area per riga, id e nome separati da un tab. */
    static final String MODELLO_NOMI =
            "{% for a in areas() %}{{ a }}\t{{ area_name(a) }}\n{% endfor %}";

    /** Il piano che contiene l'area, o il primo. */
    static int pianoDi(String area) {
        for (int i = 0; i < PIANI.size(); i++) if (PIANI.get(i).stanza(area) != null) return i;
        return 0;
    }

    /** Le entità della stanza, nell'ordine in cui arrivano. */
    static List<Ha.Entity> della(String area, List<Ha.Entity> tutte, Map<String, String> stanze) {
        List<Ha.Entity> out = new ArrayList<>();
        if (area == null) return out;
        for (Ha.Entity e : tutte) if (area.equals(stanze.get(e.id))) out.add(e);
        return out;
    }

    /** Le entità senza stanza sulla mappa (auto, fotovoltaico, ...). */
    static List<Ha.Entity> senzaStanza(List<Ha.Entity> tutte, Map<String, String> stanze) {
        List<Ha.Entity> out = new ArrayList<>();
        for (Ha.Entity e : tutte) {
            String a = stanze.get(e.id);
            if (a == null || piano(pianoDi(a)).stanza(a) == null) out.add(e);
        }
        return out;
    }

    /** Temperatura, luci accese, finestre, tapparelle, lavatrice e asciugatrice, serratura: al più 3 righe. */
    /** Un gruppo di luci le cui lampadine sono già nella stanza: si contano le lampadine, non anche il gruppo. */
    static boolean contata(Ha.Entity gruppo, List<Ha.Entity> stanza) {
        for (Ha.Entity e : stanza) if (gruppo.membri.contains(e.id)) return true;
        return false;
    }

    static Riassunto riassunto(List<Ha.Entity> stanza) {
        Riassunto r = new Riassunto();
        String temp = null;
        int luci = 0;
        int finestre = 0;
        int tapparelle = 0;
        List<String> altro = new ArrayList<>();
        for (Ha.Entity e : stanza) {
            if (!e.available()) continue;
            String d = e.domain();
            // La pompa di calore misura acqua ed esterno, non la stanza: non fa la temperatura della taverna.
            boolean stanzaVera = !e.id.contains("altherma");
            if (temp == null && stanzaVera && e.kind == Ha.Kind.CLIMATE && !Double.isNaN(e.current)) {
                temp = Ha.number(Math.round(e.current * 10) / 10.0) + "°";
            } else if (temp == null && stanzaVera && e.kind == Ha.Kind.SENSOR && e.unit.startsWith("°")) {
                try {
                    temp = Ha.number(Math.round(Double.parseDouble(e.state) * 10) / 10.0) + "°";
                } catch (NumberFormatException ignored) {
                }
            }
            if (d.equals("light") && "on".equals(e.state) && !contata(e, stanza)) luci++;
            if (e.kind == Ha.Kind.OPENING && "on".equals(e.state)) finestre++;
            if (d.equals("cover") && !"closed".equals(e.state)) tapparelle++;
            if (e.kind == Ha.Kind.LOCK) altro.add("locked".equals(e.state) ? "Chiusa a chiave" : "Non chiusa a chiave");
            if (e.id.endsWith("_stato_macchina") && attiva(e.state)) altro.add("Lavatrice: " + Casa.parola(e.state));
            if (e.id.endsWith("asciugabiancheria_stato_attuale") && attiva(e.state)) altro.add("Asciugatrice: " + Casa.parola(e.state));
        }
        if (temp != null) r.righe.add(temp);
        if (luci > 0) r.righe.add(luci == 1 ? "1 luce accesa" : luci + " luci accese");
        if (finestre > 0) r.righe.add(finestre == 1 ? "Finestra aperta" : finestre + " finestre aperte");
        if (tapparelle > 0) r.righe.add(tapparelle == 1 ? "Tapparella aperta" : tapparelle + " tapparelle aperte");
        r.righe.addAll(altro);
        while (r.righe.size() > 3) r.righe.remove(r.righe.size() - 1);
        r.accesa = luci > 0;
        r.allarme = finestre > 0;
        return r;
    }

    /**
     * La riga del riassunto in poche lettere, per le stanze strette: "2 luci accese" → "2 luci",
     * "Tapparella aperta" → "Tapp. su", "2 finestre aperte" → "2 fin. aperte". Le altre restano come sono.
     */
    static String corta(String riga) {
        String r = riga.replace(" accesa", "").replace(" accese", "");
        if (r.startsWith("Tapparell")) return "Tapp. su";
        if (r.endsWith("tapparelle aperte")) return r.replace("tapparelle aperte", "tapp. su");
        if (r.startsWith("Finestra aperta")) return "Fin. aperta";
        if (r.endsWith("finestre aperte")) return r.replace("finestre aperte", "fin. aperte");
        if (r.startsWith("Lavatrice: ")) return "Lav. " + r.substring(11).toLowerCase(java.util.Locale.ITALY);
        if (r.startsWith("Asciugatrice: ")) return "Asc. " + r.substring(14).toLowerCase(java.util.Locale.ITALY);
        return r;
    }

    private static boolean attiva(String s) {
        String p = Casa.parola(s);
        return p.equals("In funzione") || p.equals("In pausa") || p.equals("Finita") || p.equals("Antipiega")
                || p.equals("Raffreddamento") || p.equals("Errore");
    }

    /**
     * La stanza più vicina nella direzione (dx, dy: una delle quattro frecce), tra quelle selezionabili; null se non
     * ce n'è (la freccia esce dalla mappa).
     */
    static String vicina(Piano piano, String da, int dx, int dy) {
        Stanza s = piano.stanza(da);
        if (s == null) return piano.prima();
        Stanza best = null;
        float bestScore = Float.MAX_VALUE;
        for (Stanza t : piano.stanze) {
            if (t.area == null || t == s) continue;
            float ax = t.cx() - s.cx();
            float ay = t.cy() - s.cy();
            float lungo = ax * dx + ay * dy;
            if (lungo <= 0) continue;
            float laterale = Math.abs(dx != 0 ? ay : ax);
            // Solo stanze affiancate in quella direzione, o entro 45 gradi: niente salti in diagonale
            boolean affiancata = dx != 0 ? t.y1 < s.y2 && t.y2 > s.y1 : t.x1 < s.x2 && t.x2 > s.x1;
            if (!affiancata && laterale > lungo) continue;
            float score = lungo + 2 * laterale;
            if (score < bestScore) {
                bestScore = score;
                best = t;
            }
        }
        return best == null ? null : best.area;
    }
}
