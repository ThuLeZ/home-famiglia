package com.cosyhome.tv.casa;

import com.cosyhome.tv.R;

import java.util.List;
import java.util.Map;

/**
 * Il riassunto della casa che Home Famiglia mostra nel suo riquadro Jarvis: temperatura media delle stanze,
 * luci accese, finestre aperte, solare e batteria. Solo testo già pronto da mostrare, niente comandi.
 */
final class Riepilogo {
    /** "19,2°" o "" se nessuna stanza ha un termometro. */
    String temperatura = "";
    int luci;
    int finestre;
    String solare = "";
    String batteria = "";
    /** Il consumo della casa in questo momento, come "1.6 kW". */
    String consumo = "";

    static Riepilogo di(List<Ha.Entity> tutte, Map<String, String> stanze) {
        Riepilogo r = new Riepilogo();
        double somma = 0;
        int quante = 0;
        for (Pianta.Piano p : Pianta.PIANI) {
            for (Pianta.Stanza s : p.stanze) {
                if (s.area == null) continue;
                for (String riga : Pianta.riassunto(Pianta.della(s.area, tutte, stanze)).righe) {
                    if (!riga.endsWith("°")) continue;
                    try {
                        somma += Double.parseDouble(riga.substring(0, riga.length() - 1).replace(',', '.'));
                        quante++;
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }
        if (quante > 0) r.temperatura = Ha.number(Math.round(somma / quante * 10) / 10.0) + "°";
        String solare = Pianta.energia("solare"), batteria = Pianta.energia("batteria"), casa = Pianta.energia("casa");
        for (Ha.Entity e : tutte) {
            if (!e.available()) continue;
            if (e.domain().equals("light") && "on".equals(e.state) && !Pianta.contata(e, tutte)) r.luci++;
            if (e.kind == Ha.Kind.OPENING && "on".equals(e.state)) r.finestre++;
            if (e.id.equals(solare)) r.solare = Casa.valore(e);
            if (e.id.equals(batteria)) r.batteria = Casa.valore(e);
            if (e.id.equals(casa)) r.consumo = Casa.valore(e);
        }
        return r;
    }
}
