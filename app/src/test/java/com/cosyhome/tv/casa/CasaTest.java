package com.cosyhome.tv.casa;

import static org.junit.Assert.*;

import org.junit.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class CasaTest {
    private static final String STATI = "["
            + "{\"entity_id\":\"light.cucina\",\"state\":\"on\",\"attributes\":{\"friendly_name\":\"Luce Cucina\",\"brightness\":255}},"
            + "{\"entity_id\":\"switch.frigorifero\",\"state\":\"on\",\"attributes\":{\"friendly_name\":\"Frigorifero\"}},"
            + "{\"entity_id\":\"switch.filtraggio_presa_1\",\"state\":\"on\",\"attributes\":{\"friendly_name\":\"Filtraggio\"}},"
            + "{\"entity_id\":\"cover.tapparella\",\"state\":\"open\",\"attributes\":{\"friendly_name\":\"Tapparella\"}},"
            + "{\"entity_id\":\"lock.ingresso\",\"state\":\"unlocked\",\"attributes\":{\"friendly_name\":\"Porta\"}},"
            + "{\"entity_id\":\"sensor.powerwall\",\"state\":\"38.22\",\"attributes\":{\"friendly_name\":\"Powerwall\",\"unit_of_measurement\":\"%\"}},"
            + "{\"entity_id\":\"sensor.lavatrice\",\"state\":\"run\",\"attributes\":{\"friendly_name\":\"Lavatrice\"}}"
            + "]";

    private static Set<String> set(String... ids) {
        return new HashSet<>(java.util.Arrays.asList(ids));
    }

    @Test
    public void gruppoConLeLampadineSpenteAlMuroNonEAcceso() throws Exception {
        String json = "[{\"entity_id\":\"light.gruppo\",\"state\":\"on\",\"attributes\":{\"entity_id\":[\"light.lampadina\"],"
                + "\"supported_color_modes\":[\"brightness\"],\"brightness\":100}},"
                + "{\"entity_id\":\"light.lampadina\",\"state\":\"unavailable\",\"attributes\":{}},"
                + "{\"entity_id\":\"light.doppio\",\"state\":\"on\",\"attributes\":{\"entity_id\":[\"light.a\",\"light.b\"]}},"
                + "{\"entity_id\":\"light.a\",\"state\":\"on\",\"attributes\":{}},"
                + "{\"entity_id\":\"light.b\",\"state\":\"unavailable\",\"attributes\":{}}]";
        List<Ha.Entity> l = Casa.filtra(json, set("light.gruppo", "light.doppio", "light.a"), set());
        Ha.Entity g = null, d = null;
        for (Ha.Entity e : l) {
            if (e.id.equals("light.gruppo")) g = e;
            if (e.id.equals("light.doppio")) d = e;
        }
        assertFalse("Home Assistant lo lascia acceso, ma nessuna lampadina risponde", g.available());
        assertEquals("on", d.state);
        assertEquals("il gruppo non si conta due volte con la sua lampadina", "1 luce accesa", Pianta.riassunto(l).righe.get(0));
    }

    @Test
    public void tapparellaConPosizioneEOkCheNonLaMuove() throws Exception {
        String json = "[{\"entity_id\":\"cover.t\",\"state\":\"open\",\"attributes\":{\"current_position\":50}}]";
        Ha.Entity t = Casa.filtra(json, set("cover.t"), set()).get(0);
        assertEquals("Aperta al 50 %", Casa.valore(t));
        assertNull("i tasti Alza / Ferma / Abbassa la muovono, non OK sulla riga", Casa.premi(t, set("cover.t")));
    }

    @Test
    public void mostraSoloGliElenchi() throws Exception {
        List<Ha.Entity> l = Casa.filtra(STATI, set("light.cucina", "cover.tapparella"),
                set("lock.ingresso", "sensor.powerwall", "sensor.lavatrice"));
        assertEquals(5, l.size());
        for (Ha.Entity e : l) {
            assertNotEquals("switch.frigorifero", e.id);
            assertNotEquals("switch.filtraggio_presa_1", e.id);
        }
    }

    @Test
    public void comandaSoloICommandabiliEMaiLeSerrature() throws Exception {
        Set<String> c = set("light.cucina", "cover.tapparella", "lock.ingresso");
        List<Ha.Entity> l = Casa.filtra(STATI, c, set("sensor.powerwall"));
        for (Ha.Entity e : l) {
            if (e.id.equals("lock.ingresso")) assertNull(Casa.premi(e, c));
            if (e.id.equals("sensor.powerwall")) assertNull(Casa.premi(e, c));
            if (e.id.equals("light.cucina")) assertNotNull(Casa.premi(e, c));
            if (e.id.equals("cover.tapparella")) assertNull("le tapparelle si muovono con i loro tasti", Casa.premi(e, c));
        }
    }

    @Test
    public void valoriInItaliano() throws Exception {
        List<Ha.Entity> l = Casa.filtra(STATI, set("light.cucina", "cover.tapparella"),
                set("lock.ingresso", "sensor.powerwall", "sensor.lavatrice"));
        for (Ha.Entity e : l) {
            String v = Casa.valore(e);
            if (e.id.equals("light.cucina")) assertEquals("Accesa · 100 %", v);
            if (e.id.equals("cover.tapparella")) assertEquals("Aperta", v);
            if (e.id.equals("lock.ingresso")) assertEquals("Aperta", v);
            if (e.id.equals("sensor.powerwall")) assertEquals("38.2 %", v);
            if (e.id.equals("sensor.lavatrice")) assertEquals("In funzione", v);
        }
    }

    @Test
    public void rispostaDiJarvisEErroreDaRiprovare() {
        assertEquals("Ciao", Casa.risposta("{\"response\":{\"speech\":{\"plain\":{\"speech\":\"Ciao\"}}},\"conversation_id\":\"x\"}"));
        assertNull(Casa.risposta("{\"response\":{\"speech\":{\"plain\":{\"speech\":\"Sorry, I had a problem getting a response from Google\"}}}}"));
        assertEquals("x", Casa.conversazione("{\"conversation_id\":\"x\"}"));
        assertTrue(Casa.domanda("ciao", "conversation.google_ai_jarvis", null).contains("\"language\":\"it\""));
    }

    private static final String ALTHERMA = "[{\"entity_id\":\"climate.taverna_altherma_acqua_in_uscita\",\"state\":\"heat\","
            + "\"attributes\":{\"friendly_name\":\"Altherma\",\"hvac_modes\":[\"off\",\"heat\",\"cool\",\"heat_cool\"],"
            + "\"preset_modes\":[\"none\",\"away\"],\"preset_mode\":\"none\",\"min_temp\":7,\"max_temp\":35,"
            + "\"current_temperature\":34}},"
            + "{\"entity_id\":\"climate.netatmo\",\"state\":\"heat\",\"attributes\":{\"friendly_name\":\"Netatmo\","
            + "\"hvac_modes\":[\"off\",\"heat\",\"auto\"],\"preset_modes\":[\"none\",\"away\"],\"temperature\":20.5,"
            + "\"current_temperature\":20}},"
            + "{\"entity_id\":\"binary_sensor.taverna_altherma_stato_di_errore\",\"state\":\"off\","
            + "\"attributes\":{\"friendly_name\":\"Errore\",\"device_class\":\"problem\"}}]";

    private static Ha.Entity trova(List<Ha.Entity> l, String id) {
        for (Ha.Entity e : l) if (e.id.equals(id)) return e;
        throw new AssertionError(id);
    }

    @Test
    public void altherma() throws Exception {
        Set<String> c = set("climate.taverna_altherma_acqua_in_uscita");
        List<Ha.Entity> l = Casa.filtra(ALTHERMA, c, set("climate.netatmo", "binary_sensor.taverna_altherma_stato_di_errore"));
        Ha.Entity a = trova(l, "climate.taverna_altherma_acqua_in_uscita");
        assertTrue(Casa.scheda(a, c));
        assertEquals(4, Casa.modalita(a).size());
        assertEquals("Auto", Casa.modalita(a).get(3)[1]);
        assertEquals("Caldo · 34°", Casa.valore(a));

        Ha.Call m = Casa.modo(a, c, "cool");
        assertEquals("/api/services/climate/set_hvac_mode", m.path);
        assertEquals("{\"entity_id\":\"climate.taverna_altherma_acqua_in_uscita\",\"hvac_mode\":\"cool\"}", m.body);
        assertNull("già in caldo", Casa.modo(a, c, "heat"));
        assertNotNull(Casa.modo(a, c, "heat", true));
        assertNull("modalità non offerta", Casa.modo(a, c, "dry"));

        assertTrue(Casa.fuoriCasa(a));
        Ha.Call f = Casa.fuoriCasa(a, c, true);
        assertEquals("/api/services/climate/set_preset_mode", f.path);
        assertTrue(f.body.endsWith("\"preset_mode\":\"away\"}"));
        assertNull(Casa.fuoriCasa(a, c, false));

        // Curva climatica: niente attributo temperature, niente setpoint.
        assertFalse(Casa.regolabile(a, c));
        assertNull(Casa.temperatura(a, c, 30));

        // Netatmo solo in "show": sola lettura.
        Ha.Entity n = trova(l, "climate.netatmo");
        assertFalse(Casa.scheda(n, c));
        assertNull(Casa.modo(n, c, "off"));
        assertNull(Casa.fuoriCasa(n, c, true));
        assertNull(Casa.temperatura(n, c, 21));
        assertNull(Casa.passo(n, c, 1));
        assertEquals("Caldo · 20° → 20.5°", Casa.valore(n));

        assertEquals("No", Casa.valore(trova(l, "binary_sensor.taverna_altherma_stato_di_errore")));
    }

    @Test
    public void setpointQuandoCe() throws Exception {
        String j = ALTHERMA.replace("\"current_temperature\":34", "\"current_temperature\":34,\"temperature\":34.5");
        Set<String> c = set("climate.taverna_altherma_acqua_in_uscita");
        Ha.Entity a = trova(Casa.filtra(j, c, set()), "climate.taverna_altherma_acqua_in_uscita");
        assertTrue(Casa.regolabile(a, c));
        assertEquals(35.0, Casa.passoTemperatura(a, 34.5, 1), 0);
        assertEquals(35.0, Casa.passoTemperatura(a, 35, 1), 0);
        assertEquals(7.0, Casa.passoTemperatura(a, 7, -1), 0);
        assertEquals("{\"entity_id\":\"climate.taverna_altherma_acqua_in_uscita\",\"temperature\":34}",
                Casa.temperatura(a, c, 34).body);
        assertNull(Casa.temperatura(a, c, 34.5));
        String nullo = ALTHERMA.replace("\"current_temperature\":34", "\"current_temperature\":34,\"temperature\":null");
        assertFalse(Casa.regolabile(trova(Casa.filtra(nullo, c, set()), "climate.taverna_altherma_acqua_in_uscita"), c));
    }
}
