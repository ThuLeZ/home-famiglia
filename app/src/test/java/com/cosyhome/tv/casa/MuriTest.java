package com.cosyhome.tv.casa;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class MuriTest {
    @Test
    public void muriPiuSottiliMaiSottoIlMinimo() {
        assertEquals(12f, MappaView.sottile(30f, 2f), 0.001);
        assertEquals(2f, MappaView.sottile(4f, 2f), 0.001);
        assertEquals(1f, MappaView.sottile(1f, 2f), 0.001);
    }
}
