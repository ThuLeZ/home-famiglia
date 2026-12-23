package com.cosyhome.tv.casa;

import com.cosyhome.tv.R;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Aggiunte per la casa: solo le entità di due elenchi scelti dal proprietario (comandabili e sola lettura), i valori
 * in italiano e la conversazione con Jarvis. Nessun tipo Android e nessuna rete: i test JVM la coprono.
 */
final class Casa {
    private Casa() {
    }

    /** Le righe da mostrare: solo gli id dei due elenchi. Tutto il resto di Home Assistant non compare. */
    static List<Ha.Entity> filtra(String json, Set<String> comandabili, Set<String> visibili) throws JSONException {
        JSONArray all = new JSONArray(json);
        List<Ha.Entity> out = new ArrayList<>();
        Map<String, String> stati = new HashMap<>();
        for (int i = 0; i < all.length(); i++) {
            JSONObject o = all.optJSONObject(i);
            if (o == null) continue;
            String id = o.optString("entity_id", "");
            stati.put(id, o.optString("state", ""));
            if (!comandabili.contains(id) && !visibili.contains(id)) continue;
            Ha.Entity e = Ha.entity(o);
            if (e == null) e = generica(o, id);
            if (e != null) out.add(e);
        }
        out.sort((a, b) -> a.kind != b.kind ? a.kind.compareTo(b.kind) : a.name.compareToIgnoreCase(b.name));
        for (int i = 0; i < out.size(); i++) out.set(i, gruppo(out.get(i), stati));
        return out;
    }

    /**
     * Un gruppo di luci (Hue) le cui lampadine non rispondono tutte, di solito spente dall'interruttore a muro:
     * Home Assistant lo lascia "acceso" con l'ultimo stato. Per la TV è non disponibile, non una luce accesa.
     */
    static Ha.Entity gruppo(Ha.Entity e, Map<String, String> stati) {
        if (e.membri.isEmpty()) return e;
        boolean qualcuna = false, accesa = false;
        for (String m : e.membri) {
            String s = stati.get(m);
            if (s == null) return e;
            if (!s.equals("unavailable") && !s.equals("unknown")) qualcuna = true;
            if (s.equals("on")) accesa = true;
        }
        String stato = !qualcuna ? "unavailable" : accesa ? "on" : "off";
        if (stato.equals(e.state)) return e;
        Ha.Entity g = new Ha.Entity(e.id, e.kind, e.name, stato, stato.equals("on") ? e.brightness : -1, e.current, e.target, e.unit);
        g.dimmable = e.dimmable;
        g.membri = e.membri;
        return g;
    }

    /** Tapparelle e sensori che l'add-on originale non mostra: una tapparella come interruttore, il resto come valore. */
    private static Ha.Entity generica(JSONObject o, String id) {
        JSONObject a = o.optJSONObject("attributes");
        if (a == null) a = new JSONObject();
        int dot = id.indexOf('.');
        if (dot <= 0) return null;
        String name = a.optString("friendly_name", id.substring(dot + 1).replace('_', ' '));
        String state = o.optString("state", "");
        if (id.startsWith("binary_sensor.")) {
            String si = state.equals("on") ? "Sì" : state.equals("off") ? "No" : state;
            return new Ha.Entity(id, Ha.Kind.SENSOR, name, si, -1, Double.NaN, Double.NaN, "");
        }
        if (id.startsWith("cover.")) {
            Ha.Entity t = new Ha.Entity(id, Ha.Kind.TOGGLE, name, state, -1, Double.NaN, Double.NaN, "");
            t.posizione = a.isNull("current_position") ? -1 : a.optInt("current_position", -1);
            return t;
        }
        return new Ha.Entity(id, Ha.Kind.SENSOR, name, state, -1, Double.NaN, Double.NaN,
                a.optString("unit_of_measurement", ""));
    }

    /** OK su una riga: solo se l'entità è nell'elenco dei comandabili. Le serrature mai. */
    static Ha.Call premi(Ha.Entity e, Set<String> comandabili) {
        // Le tapparelle hanno i loro tasti Alza / Ferma / Abbassa: OK sulla riga non le muove a caso.
        if (e.domain().equals("cover")) return null;
        return comandabili.contains(e.id) && e.kind != Ha.Kind.LOCK ? Ha.press(e) : null;
    }

    /** Sinistra/destra: solo luci comandabili (luminosità). Termostati in sola lettura. */
    static Ha.Call passo(Ha.Entity e, Set<String> comandabili, int direzione) {
        return comandabili.contains(e.id) && e.domain().equals("light") ? Ha.step(e, direzione) : null;
    }

    /** Le modalità della pompa di calore che la TV offre, nell'ordine dei pulsanti. */
    private static final String[][] MODALITA = {
            {"off", "Spento"}, {"heat", "Caldo"}, {"cool", "Freddo"}, {"heat_cool", "Auto"}, {"auto", "Auto"},
    };

    /** Un clima con la scheda comandi: solo se è nell'elenco dei comandabili. Quelli in "show" restano in sola lettura. */
    static boolean scheda(Ha.Entity e, Set<String> comandabili) {
        return e.kind == Ha.Kind.CLIMATE && comandabili.contains(e.id);
    }

    /** I pulsanti di modalità che l'entità accetta (dal suo hvac_modes): coppie {modalità, etichetta}. */
    static List<String[]> modalita(Ha.Entity e) {
        List<String[]> out = new ArrayList<>();
        for (String[] m : MODALITA) {
            if (!e.modes.contains(m[0])) continue;
            if (m[0].equals("auto") && e.modes.contains("heat_cool")) continue;
            out.add(m);
        }
        return out;
    }

    /** Il nome italiano della modalità, o "" se non è una delle quattro. */
    static String nomeModalita(String stato) {
        for (String[] m : MODALITA) if (m[0].equals(stato)) return m[1];
        return "";
    }

    /** climate.set_hvac_mode; null se non comandabile, non disponibile, modalità non accettata o già attiva. */
    static Ha.Call modo(Ha.Entity e, Set<String> comandabili, String modo) {
        return modo(e, comandabili, modo, false);
    }

    /** anche: invia pure se lo stato è già quello (serve ad annullare un comando partito e non ancora arrivato). */
    static Ha.Call modo(Ha.Entity e, Set<String> comandabili, String modo, boolean anche) {
        if (!scheda(e, comandabili) || !e.available() || !e.modes.contains(modo) || (!anche && modo.equals(e.state))) return null;
        return Ha.call("climate", "set_hvac_mode", e.id, "\"hvac_mode\":" + JSONObject.quote(modo));
    }

    /** "Fuori casa" c'è solo se l'entità ha i preset away e none. */
    static boolean fuoriCasa(Ha.Entity e) {
        return e.presets.contains("away") && e.presets.contains("none");
    }

    static boolean via(Ha.Entity e) {
        return "away".equals(e.preset);
    }

    /** climate.set_preset_mode away o none; null se non serve o non si può. */
    static Ha.Call fuoriCasa(Ha.Entity e, Set<String> comandabili, boolean si) {
        return fuoriCasa(e, comandabili, si, false);
    }

    static Ha.Call fuoriCasa(Ha.Entity e, Set<String> comandabili, boolean si, boolean anche) {
        if (!scheda(e, comandabili) || !e.available() || !fuoriCasa(e) || (!anche && via(e) == si)) return null;
        return Ha.call("climate", "set_preset_mode", e.id, "\"preset_mode\":" + JSONObject.quote(si ? "away" : "none"));
    }

    /** Il setpoint si regola solo se l'attributo temperature c'è (con la curva climatica spesso manca). */
    static boolean regolabile(Ha.Entity e, Set<String> comandabili) {
        return scheda(e, comandabili) && e.available() && !Double.isNaN(e.target);
    }

    /** Il valore dopo un passo di mezzo grado, entro min_temp e max_temp. */
    static double passoTemperatura(Ha.Entity e, double da, int direzione) {
        double t = Math.round((da + direzione * 0.5) * 2) / 2.0;
        if (!Double.isNaN(e.min)) t = Math.max(e.min, t);
        if (!Double.isNaN(e.max)) t = Math.min(e.max, t);
        return t;
    }

    /** climate.set_temperature; null se non regolabile o se il valore è già quello. */
    static Ha.Call temperatura(Ha.Entity e, Set<String> comandabili, double t) {
        return temperatura(e, comandabili, t, false);
    }

    static Ha.Call temperatura(Ha.Entity e, Set<String> comandabili, double t, boolean anche) {
        if (!regolabile(e, comandabili) || (!anche && t == e.target)) return null;
        return Ha.call("climate", "set_temperature", e.id, "\"temperature\":" + Ha.number(t));
    }

    static String sezione(Ha.Kind k) {
        switch (k) {
            case SCENE: return "Scene";
            case TOGGLE: return "Luci e tapparelle";
            case CLIMATE: return "Clima";
            case SENSOR: return "Casa";
            case OPENING: return "Finestre";
            default: return "Serrature (solo stato)";
        }
    }

    /** Il valore a destra, in italiano. */
    static String valore(Ha.Entity e) {
        if (!e.available()) return "Non disponibile";
        String s = e.state;
        if (e.domain().equals("cover")) {
            switch (s) {
                case "open": return e.posizione > 0 && e.posizione < 100 ? "Aperta al " + e.posizione + " %" : "Aperta";
                case "closed": return "Chiusa";
                case "opening": return "In salita…";
                case "closing": return "In discesa…";
                default: return s;
            }
        }
        switch (e.kind) {
            case TOGGLE:
                boolean on = "on".equals(s);
                return on && e.brightness >= 0 ? "Accesa · " + e.brightness + " %" : on ? "Accesa" : "Spenta";
            case OPENING:
                return "on".equals(s) ? "Aperta" : "Chiusa";
            case LOCK:
                return "locked".equals(s) ? "Chiusa a chiave" : "unlocked".equals(s) ? "Aperta" : s;
            case CLIMATE:
                String v = e.value();
                String m = nomeModalita(s);
                if (m.isEmpty()) return v.isEmpty() ? parola(s) : v;
                return v.isEmpty() ? m : m + " · " + v;
            case SENSOR:
                try {
                    double d = Double.parseDouble(s);
                    String u = e.unit.isEmpty() ? "" : (e.unit.startsWith("°") ? e.unit : " " + e.unit);
                    return Ha.number(Math.round(d * 10) / 10.0) + u;
                } catch (NumberFormatException x) {
                    return parola(s);
                }
            default:
                return e.value();
        }
    }

    /** Stati in inglese di lavatrice, asciugatrice e Wallbox resi in italiano; il resto com'è. */
    static String parola(String s) {
        switch (s.toLowerCase(Locale.ROOT)) {
            case "idle": case "stop": case "power_off": return "Ferma";
            case "run": case "running": return "In funzione";
            case "pause": return "In pausa";
            case "end": return "Finita";
            case "cooling": return "Raffreddamento";
            case "wrinkle_care": return "Antipiega";
            case "ready": return "Pronta";
            case "charging": return "In carica";
            case "error": return "Errore";
            default: return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1).replace('_', ' ');
        }
    }

    /** Corpo della richiesta a /api/conversation/process. */
    static String domanda(String testo, String agente, String conversazione) {
        JSONObject o = new JSONObject();
        try {
            o.put("text", testo);
            o.put("language", "it");
            if (agente != null && !agente.isEmpty()) o.put("agent_id", agente);
            if (conversazione != null && !conversazione.isEmpty()) o.put("conversation_id", conversazione);
        } catch (JSONException ignored) {
        }
        return o.toString();
    }

    /** Il testo della risposta; null se manca o se è l'errore del modello sovraccarico (da riprovare in locale). */
    static String risposta(String json) {
        try {
            JSONObject r = new JSONObject(json).getJSONObject("response");
            String t = r.getJSONObject("speech").getJSONObject("plain").optString("speech", "");
            if (t.isEmpty() || t.contains("problem getting a response") || t.contains("\"code\": 503")) return null;
            return t;
        } catch (JSONException e) {
            return null;
        }
    }

    /** L'id della conversazione restituito, per continuare il discorso. */
    static String conversazione(String json) {
        try {
            return new JSONObject(json).optString("conversation_id", "");
        } catch (JSONException e) {
            return "";
        }
    }
}
