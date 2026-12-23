package com.cosyhome.tv.tricore;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;

public class SoleTest {
    private static long ora(int mese, int giorno, int h, int m) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("Europe/Rome"));
        c.clear();
        c.set(2026, mese, giorno, h, m);
        return c.getTimeInMillis();
    }

    @Test
    public void comeLaHomeASalerno() {
        // 23 dicembre a Salerno: sorge verso le 7:26, tramonta verso le 16:41.
        assertEquals(Sole.Fase.NOTTE, Sole.fase(ora(Calendar.DECEMBER, 23, 6, 0), Stagione.Season.CHRISTMAS));
        assertEquals(Sole.Fase.ALBA, Sole.fase(ora(Calendar.DECEMBER, 23, 7, 30), Stagione.Season.CHRISTMAS));
        assertEquals(Sole.Fase.GIORNO, Sole.fase(ora(Calendar.DECEMBER, 23, 12, 0), Stagione.Season.CHRISTMAS));
        assertEquals(Sole.Fase.TRAMONTO, Sole.fase(ora(Calendar.DECEMBER, 23, 16, 30), Stagione.Season.CHRISTMAS));
        assertEquals(Sole.Fase.NOTTE, Sole.fase(ora(Calendar.DECEMBER, 23, 18, 0), Stagione.Season.CHRISTMAS));
        // Ad Halloween di giorno è buio come nella Home.
        assertEquals(Sole.Fase.NOTTE, Sole.fase(ora(Calendar.OCTOBER, 31, 12, 0), Stagione.Season.HALLOWEEN));
    }
}
