package com.cosyhome.tv.casa;

import static org.junit.Assert.*;

import org.junit.Test;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class RiepilogoTest {
    private static Ha.Entity e(String id, Ha.Kind k, String state, double current, String unit) {
        return new Ha.Entity(id, k, id, state, -1, current, Double.NaN, unit);
    }

    @org.junit.Before
    public void casaDiProva() throws Exception {
        Pianta.leggi(PiantaTest.CASA_DI_PROVA);
    }

    @Test
    public void mediaDelleStanzeLuciFinestreEnergia() {
        List<Ha.Entity> tutte = Arrays.asList(
                e("climate.taverna", Ha.Kind.CLIMATE, "heat", 21.0, "°C"),
                e("sensor.temp_cucina", Ha.Kind.SENSOR, "18", Double.NaN, "°C"),
                e("light.cucina", Ha.Kind.TOGGLE, "on", Double.NaN, ""),
                e("light.taverna", Ha.Kind.TOGGLE, "off", Double.NaN, ""),
                e("light.giardino", Ha.Kind.TOGGLE, "on", Double.NaN, ""),
                e("binary_sensor.finestra_cucina", Ha.Kind.OPENING, "on", Double.NaN, ""),
                e("sensor.solare", Ha.Kind.SENSOR, "1.24", Double.NaN, "kW"),
                e("sensor.batteria", Ha.Kind.SENSOR, "23.6", Double.NaN, "%"),
                e("sensor.consumo", Ha.Kind.SENSOR, "1.552", Double.NaN, "kW"));
        Map<String, String> stanze = new HashMap<>();
        stanze.put("climate.taverna", "taverna");
        stanze.put("sensor.temp_cucina", "cucina");
        stanze.put("light.cucina", "cucina");
        Riepilogo r = Riepilogo.di(tutte, stanze);
        assertEquals("19.5°", r.temperatura);
        assertEquals("le luci accese di tutta la casa, anche fuori dalle stanze", 2, r.luci);
        assertEquals(1, r.finestre);
        assertEquals("1.2 kW", r.solare);
        assertEquals("23.6 %", r.batteria);
        assertEquals("il consumo della casa in questo momento", "1.6 kW", r.consumo);
    }

    @Test
    public void senzaDatiRestaVuoto() {
        Riepilogo r = Riepilogo.di(Arrays.asList(), new HashMap<>());
        assertEquals("", r.temperatura);
        assertEquals(0, r.luci);
        assertEquals("", r.solare);
    }
}
