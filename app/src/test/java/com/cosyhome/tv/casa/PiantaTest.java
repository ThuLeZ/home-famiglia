package com.cosyhome.tv.casa;

import static org.junit.Assert.*;

import org.junit.Test;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class PiantaTest {
    private static Ha.Entity e(String id, Ha.Kind k, String state, double current, String unit) {
        return new Ha.Entity(id, k, id, state, -1, current, Double.NaN, unit);
    }

    /** Una casa di prova, non quella vera: la pianta vera arriva solo sulla TV. */
    static final String CASA_DI_PROVA = "{\"piani\":["
            + "{\"nome\":\"Sopra\",\"stanze\":["
            + "{\"area\":\"studio\",\"nome\":\"Studio\",\"x1\":0,\"y1\":0,\"x2\":100,\"y2\":100},"
            + "{\"area\":\"camera\",\"nome\":\"Camera\",\"x1\":110,\"y1\":0,\"x2\":300,\"y2\":100},"
            + "{\"area\":null,\"nome\":\"Corridoio\",\"x1\":0,\"y1\":110,\"x2\":300,\"y2\":140},"
            + "{\"area\":\"bagno\",\"nome\":\"Bagno\",\"x1\":0,\"y1\":150,\"x2\":100,\"y2\":250},"
            + "{\"area\":\"ufficio\",\"nome\":\"Ufficio\",\"x1\":110,\"y1\":150,\"x2\":300,\"y2\":250}],"
            + "\"muri\":[0,0,300,4],\"arredi\":[]},"
            + "{\"nome\":\"Sotto\",\"stanze\":["
            + "{\"area\":\"taverna\",\"nome\":\"Taverna\",\"x1\":0,\"y1\":0,\"x2\":200,\"y2\":100},"
            + "{\"area\":\"cucina\",\"nome\":\"Cucina\",\"x1\":210,\"y1\":0,\"x2\":300,\"y2\":100},"
            + "{\"area\":\"giardino\",\"nome\":\"Giardino\",\"x1\":0,\"y1\":120,\"x2\":300,\"y2\":200,\"fuori\":true}]}],"
            + "\"energia\":[{\"id\":\"sensor.solare\",\"nome\":\"Solare\",\"ruolo\":\"solare\"},"
            + "{\"id\":\"sensor.consumo\",\"nome\":\"Casa\",\"ruolo\":\"casa\"},"
            + "{\"id\":\"sensor.batteria\",\"nome\":\"Batteria\",\"ruolo\":\"batteria\"}]}";

    @org.junit.Before
    public void casaDiProva() throws Exception {
        Pianta.leggi(CASA_DI_PROVA);
    }

    @Test
    public void iNomiDiHomeAssistantVinconoSuQuelliDellaPianta() {
        Map<String, String> n = Pianta.nomiAree("ufficio\tSala lettura\nbagno\t \nriga storta\n\tsenza id\n");
        assertEquals(1, n.size());
        assertEquals("Sala lettura", n.get("ufficio"));
        Pianta.Piano p = Pianta.PIANI.get(0);
        try {
            Pianta.NOMI = n;
            assertEquals("Sala lettura", Pianta.nome(p.stanza("ufficio")));
            assertEquals("senza nome in Home Assistant resta quello della pianta", "Bagno", Pianta.nome(p.stanza("bagno")));
        } finally {
            Pianta.NOMI = java.util.Collections.emptyMap();
        }
        assertEquals("Ufficio", Pianta.nome(p.stanza("ufficio")));
    }

    @Test
    public void frecceTraLeStanze() {
        Pianta.Piano p = Pianta.PIANI.get(0);
        assertEquals("camera", Pianta.vicina(p, "studio", 1, 0));
        assertEquals("studio", Pianta.vicina(p, "camera", -1, 0));
        assertEquals("bagno", Pianta.vicina(p, "studio", 0, 1));
        assertEquals("ufficio", Pianta.vicina(p, "bagno", 1, 0));
        assertNull("oltre il bordo la freccia esce dalla mappa", Pianta.vicina(p, "camera", 1, 0));
        assertNull("il corridoio non si seleziona", p.stanza(null));
    }

    @Test
    public void laPiantaArrivaDalFile() {
        assertEquals(2, Pianta.PIANI.size());
        assertEquals(1, Pianta.pianoDi("taverna"));
        assertTrue(Pianta.PIANI.get(1).stanza("giardino").fuori);
        assertArrayEquals(new int[]{0, 0, 300, 4}, Pianta.PIANI.get(0).muri);
        assertEquals("sensor.batteria", Pianta.energia("batteria"));
        assertEquals("sensor.consumo", Pianta.energia("casa"));
        assertEquals("", Pianta.energia("vento"));
    }

    @Test
    public void senzaPiantaUnPianoVuoto() throws Exception {
        Pianta.leggi("{}");
        assertTrue(Pianta.PIANI.isEmpty());
        assertTrue(Pianta.piano(0).stanze.isEmpty());
        assertNull(Pianta.piano(0).prima());
    }

    @Test
    public void riassuntoDellaStanza() {
        List<Ha.Entity> tutte = Arrays.asList(
                e("climate.taverna", Ha.Kind.CLIMATE, "heat", 21.46, "°C"),
                e("light.a", Ha.Kind.TOGGLE, "on", Double.NaN, ""),
                e("light.b", Ha.Kind.TOGGLE, "on", Double.NaN, ""),
                e("binary_sensor.finestra", Ha.Kind.OPENING, "on", Double.NaN, ""),
                e("light.altrove", Ha.Kind.TOGGLE, "on", Double.NaN, ""),
                e("sensor.tesla", Ha.Kind.SENSOR, "80", Double.NaN, "%"));
        Map<String, String> stanze = new HashMap<>();
        stanze.put("climate.taverna", "taverna");
        stanze.put("light.a", "taverna");
        stanze.put("light.b", "taverna");
        stanze.put("binary_sensor.finestra", "taverna");
        stanze.put("light.altrove", "cucina");
        Pianta.Riassunto r = Pianta.riassunto(Pianta.della("taverna", tutte, stanze));
        assertEquals(Arrays.asList("21.5°", "2 luci accese", "Finestra aperta"), r.righe);
        assertTrue(r.accesa);
        assertTrue(r.allarme);
        assertEquals(1, Pianta.senzaStanza(tutte, stanze).size());
        Pianta.Riassunto spenta = Pianta.riassunto(Pianta.della("ufficio", tutte, stanze));
        assertTrue(spenta.righe.isEmpty());
        assertFalse(spenta.accesa);
    }

    @Test
    public void lavatriceSoloQuandoLavora() {
        List<Ha.Entity> l = Arrays.asList(e("sensor.samsung_washer_x_stato_macchina", Ha.Kind.SENSOR, "run", Double.NaN, ""));
        assertEquals(Arrays.asList("Lavatrice: In funzione"), Pianta.riassunto(l).righe);
        l = Arrays.asList(e("sensor.samsung_washer_x_stato_macchina", Ha.Kind.SENSOR, "stop", Double.NaN, ""));
        assertTrue(Pianta.riassunto(l).righe.isEmpty());
    }

    @Test
    public void laPompaDiCaloreNonFaLaTemperaturaDellaStanza() {
        java.util.List<Ha.Entity> l = new java.util.ArrayList<>();
        l.add(new Ha.Entity("climate.taverna_altherma_acqua_in_uscita", Ha.Kind.CLIMATE, "Altherma", "heat", -1, 34, Double.NaN, "°"));
        l.add(new Ha.Entity("sensor.taverna_altherma_temperatura_esterna", Ha.Kind.SENSOR, "Esterna", "4", -1, Double.NaN, Double.NaN, "°C"));
        l.add(new Ha.Entity("climate.taverna_taverna", Ha.Kind.CLIMATE, "Taverna", "heat", -1, 19.5, 20, "°"));
        assertEquals("19.5°", Pianta.riassunto(l).righe.get(0));
    }
}
