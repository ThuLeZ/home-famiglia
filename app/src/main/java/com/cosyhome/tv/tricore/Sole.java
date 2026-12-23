package com.cosyhome.tv.tricore;

import com.cosyhome.tv.R;

import java.util.Calendar;

/**
 * La luce dell'ora come la decide Home Famiglia (Sun.phase): alba e tramonto veri a Salerno, il posto di Home
 * Famiglia, con l'alba da 40 minuti prima a 50 dopo il sorgere, il giorno fino a 50 minuti prima del tramonto, il
 * tramonto fino a 40 minuti dopo, poi la notte. Ad Halloween è sempre buio, tranne il tramonto.
 */
final class Sole {
    static final double LAT = 40.68, LON = 14.77;
    private static final long MIN = 60_000L;

    enum Fase { ALBA, GIORNO, TRAMONTO, NOTTE }

    private Sole() {
    }

    static Fase fase(long ora, Stagione.Season s) {
        long[] sole = sorgeTramonta(ora, LAT, LON);
        long sorge = sole[0], tramonta = sole[1];
        Fase f;
        if (ora >= sorge - 40 * MIN && ora < sorge + 50 * MIN) f = Fase.ALBA;
        else if (ora >= sorge + 50 * MIN && ora < tramonta - 50 * MIN) f = Fase.GIORNO;
        else if (ora >= tramonta - 50 * MIN && ora < tramonta + 40 * MIN) f = Fase.TRAMONTO;
        else f = Fase.NOTTE;
        if (s == Stagione.Season.HALLOWEEN && f != Fase.TRAMONTO) f = Fase.NOTTE;
        return f;
    }

    /** Come SeasonBackground della Home: +0.14 di giorno, -0.22 di notte, 0 all'alba e al tramonto. */
    static float luce(Fase f) {
        return f == Fase.GIORNO ? 0.14f : f == Fase.NOTTE ? -0.22f : 0f;
    }

    /** Stagione e luce adesso, come le userebbe la Home. */
    static float luceAdesso(Calendar ora) {
        return luce(fase(ora.getTimeInMillis(), Stagione.at(ora)));
    }

    /** {sorge, tramonta} in millisecondi per il giorno UTC che contiene il momento dato (equazione dell'alba). */
    static long[] sorgeTramonta(long at, double latitudine, double longitudine) {
        double julianNoon = Math.floor(at / 86_400_000.0) + 2440587.5 + 0.5;
        double n = Math.round(julianNoon - 2451545.0 + 0.0008);
        double meanNoon = n - longitudine / 360.0;
        double m = norm(357.5291 + 0.98560028 * meanNoon);
        double mr = Math.toRadians(m);
        double c = 1.9148 * Math.sin(mr) + 0.0200 * Math.sin(2 * mr) + 0.0003 * Math.sin(3 * mr);
        double lambda = Math.toRadians(norm(m + c + 180 + 102.9372));
        double transit = 2451545.0 + meanNoon + 0.0053 * Math.sin(mr) - 0.0069 * Math.sin(2 * lambda);
        double sinDecl = Math.sin(lambda) * Math.sin(Math.toRadians(23.4397));
        double cosDecl = Math.cos(Math.asin(sinDecl));
        double lat = Math.toRadians(latitudine);
        double cosHour = (Math.sin(Math.toRadians(-0.833)) - Math.sin(lat) * sinDecl) / (Math.cos(lat) * cosDecl);
        double hourAngle = Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, cosHour))));
        return new long[]{millis(transit - hourAngle / 360.0), millis(transit + hourAngle / 360.0)};
    }

    private static double norm(double d) {
        double r = d % 360.0;
        return r < 0 ? r + 360.0 : r;
    }

    private static long millis(double julian) {
        return Math.round((julian - 2440587.5) * 86_400_000.0);
    }
}
