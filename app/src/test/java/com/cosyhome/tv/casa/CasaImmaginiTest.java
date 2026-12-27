package com.cosyhome.tv.casa;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class CasaImmaginiTest {
    private static final String[] FILE = {"piano_primo.webp", "piano_terra.webp", "matrimoniale.webp", "bagno_blu.webp",
            "salotto.webp", "bagno_salotto.webp", "camera_rossa.webp", "cucina.webp", "studio.webp"};

    @Test
    public void sceglieDalNome() {
        assertEquals("matrimoniale.webp", CasaImmagini.scegli("Camera matrimoniale", FILE));
        assertEquals("bagno_salotto.webp", CasaImmagini.scegli("Bagno salotto", FILE));
        assertEquals("salotto.webp", CasaImmagini.scegli("Salotto", FILE));
        assertEquals("camera_rossa.webp", CasaImmagini.scegli("Camera Rossa", FILE));
        assertEquals("studio.webp", CasaImmagini.scegli("Studio", FILE));
        assertEquals("cucina.webp", CasaImmagini.scegli("Cucìna", FILE));
    }

    @Test
    public void senzaImmagineNiente() {
        assertNull(CasaImmagini.scegli("Acquario", FILE));
        assertNull(CasaImmagini.scegli("Bagno", FILE));
        assertNull(CasaImmagini.scegli("Primo", FILE));
        assertNull(CasaImmagini.scegli(null, FILE));
        assertNull(CasaImmagini.scegli("Cucina", null));
    }

    @Test
    public void soloNomiSicuri() {
        assertTrue(CasaImmagini.nomeValido("casa3d_piano_terra.webp"));
        assertFalse(CasaImmagini.nomeValido("casa3d_../x.webp"));
        assertFalse(CasaImmagini.nomeValido("casa3d_x.jpg"));
        assertFalse(CasaImmagini.nomeValido("pianta.json"));
    }
}
