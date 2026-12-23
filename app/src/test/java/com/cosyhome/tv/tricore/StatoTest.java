package com.cosyhome.tv.tricore;

import static org.junit.Assert.*;

import org.junit.Test;

import java.util.List;

public class StatoTest {
    private static String valore(List<Stato.Riga> l, String nome) {
        for (Stato.Riga r : l) if (r.nome.equals(nome)) return r.valore;
        return null;
    }

    @Test
    public void righeDaTriCore() throws Exception {
        String json = "{\"success\":true,\"date\":\"2026-12-22\",\"recovery\":{\"score\":74,\"semaphore\":\"VERDE\",\"hrv\":68,"
                + "\"baselineHrv\":62,\"restingHr\":48,\"sleepHours\":7.5,\"sleepPerformance\":91},"
                + "\"load\":{\"ctl\":61.2,\"atl\":70,\"tsb\":-8.8},\"race\":{\"name\":\"Cervia 70.3\",\"date\":\"2027-09-19\",\"daysTo\":271},"
                + "\"today\":[{\"title\":\"Z2\",\"discipline\":\"bike\",\"durationMin\":80,\"tss\":65,\"done\":false}],\"tomorrow\":[]}";
        List<Stato.Riga> l = Stato.righe(json);
        assertEquals("74 % · verde", valore(l, "Recupero"));
        assertEquals("68 ms  (base 62 ms)", valore(l, "HRV"));
        assertEquals("7.5 h · 91 %", valore(l, "Sonno"));
        assertEquals("-8.8", valore(l, "Forma (TSB)"));
        assertEquals("271 giorni", valore(l, "Cervia 70.3"));
        assertEquals("80 min", valore(l, "Bici · Z2"));
        assertEquals("", valore(l, "Nessuna seduta in programma"));
    }

    @Test
    public void collegamentoDalLinkDiTriCore() {
        String code = "0123456789abcdef0123456789abcdef0123456789abcdef";
        String[] a = Stato.collegamento("https://tricore.example.app/tv#" + code);
        assertArrayEquals(new String[]{"https://tricore.example.app/api/status/feed.json", code}, a);
        assertArrayEquals(a, Stato.collegamento(" https://tricore.example.app/api/status/feed.json?t=" + code + " "));
        assertNull(Stato.collegamento("http://tricore.example.app/tv#" + code));
        assertNull(Stato.collegamento("https://tricore.example.app/tv#corto"));
        assertNull(Stato.collegamento(""));
    }

    @Test
    public void datiMancantiSonoND() throws Exception {
        List<Stato.Riga> l = Stato.righe("{\"recovery\":{\"score\":null,\"hrv\":null,\"baselineHrv\":null,\"restingHr\":null,"
                + "\"sleepHours\":null,\"sleepPerformance\":null,\"semaphore\":null},\"load\":{\"ctl\":null,\"atl\":null,\"tsb\":null},"
                + "\"race\":{\"name\":null,\"date\":null,\"daysTo\":null},\"today\":[],\"tomorrow\":[]}");
        assertEquals("n/d", valore(l, "Recupero"));
        assertEquals("n/d", valore(l, "HRV"));
        assertEquals("n/d", valore(l, "Sonno"));
        assertEquals("n/d", valore(l, "Forma (TSB)"));
        assertNull(valore(l, "Gara"));
    }

    @Test
    public void livelliDelCorpo() throws Exception {
        Stato.Livelli l = Stato.livelli("{\"recovery\":{\"score\":80,\"hrv\":60,\"baselineHrv\":60,"
                + "\"sleepPerformance\":null,\"semaphore\":\"VERDE\"},\"load\":{\"tsb\":-30}}");
        org.junit.Assert.assertEquals(0.8, l.recupero, 1e-9);
        org.junit.Assert.assertEquals(0.5, l.hrv, 1e-9);
        org.junit.Assert.assertEquals(0.0, l.forma, 1e-9);
        org.junit.Assert.assertTrue(Double.isNaN(l.sonno));
        org.junit.Assert.assertEquals("n/d", l.testoSonno);
        org.junit.Assert.assertEquals("VERDE", l.semaforo);
    }
}
