package com.cosyhome.tv.camere;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;

public class CamereTest {
    @Test
    public void leggeLaConfigurazione() throws Exception {
        Camere.Impostazioni i = Camere.leggi("{\"url\":\"http://192.168.1.10/\",\"token\":\"x\","
                + "\"esterne\":[{\"id\":\"camera.a\",\"nome\":\"A\"},{\"id\":\"camera.b\",\"nome\":\"B\",\"blink\":true}],"
                + "\"interne\":[]}");
        assertEquals("http://192.168.1.10", i.url);
        assertEquals(2, i.esterne.size());
        assertFalse(i.esterne.get(0).blink);
        assertTrue(i.esterne.get(1).blink);
        assertEquals(0, i.interne.size());
    }

    @Test(expected = Exception.class)
    public void rifiutaSenzaToken() throws Exception {
        Camere.leggi("{\"url\":\"http://h\",\"token\":\"\"}");
    }

    @Test(expected = Exception.class)
    public void rifiutaIdStrani() throws Exception {
        Camere.leggi("{\"url\":\"http://h\",\"token\":\"t\",\"esterne\":[{\"id\":\"../api/config\"}]}");
    }

    @Test
    public void dataDellaFotoBlink() {
        assertEquals(1738851327000L, Camere.scattoBlink("https://x/thumbnail.jpg?ts=1738851327&ext="));
        assertEquals(0, Camere.scattoBlink("https://x/thumbnail.jpg"));
        assertEquals(0, Camere.scattoBlink(null));
    }

    @Test
    public void etaFoto() {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Rome"));
        Calendar c = Calendar.getInstance();
        c.set(2026, Calendar.DECEMBER, 22, 21, 0, 0);
        long adesso = c.getTimeInMillis();
        c.set(2026, Calendar.DECEMBER, 22, 14, 5, 0);
        assertEquals("foto di oggi alle 14:05", Camere.etaFoto(c.getTimeInMillis(), adesso));
        c.set(2026, Calendar.DECEMBER, 21, 9, 30, 0);
        assertEquals("foto di ieri alle 9:30", Camere.etaFoto(c.getTimeInMillis(), adesso));
        c.set(2026, Calendar.AUGUST, 12, 9, 30, 0);
        assertEquals("foto del 12/08/2026", Camere.etaFoto(c.getTimeInMillis(), adesso));
        assertEquals("foto salvata, data sconosciuta", Camere.etaFoto(0, adesso));
    }

    @Test
    public void griglia() {
        assertEquals(2, Camere.colonne(4));
        assertEquals(3, Camere.colonne(5));
        assertEquals(3, Camere.colonne(6));
        assertEquals(1, Camere.riduzione(1280, 900));
        assertEquals(2, Camere.riduzione(1920, 600));
        assertEquals(4, Camere.riduzione(1920, 400));
    }
}
