package com.cosyhome.tv.tricore;

import com.cosyhome.tv.R;

import android.content.Context;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.InputStream;

/**
 * Il corpo dell'ologramma, letto da res/raw/corpo.bin (preparato sull'iMac da prepara-corpo.py dal corpo di
 * MakeHuman, CC0): vertici con la loro parte (0 testa, 1 busto, 2 braccia, 3 gambe), triangoli e spigoli della
 * griglia. Qui anche la geometria comune al disegno OpenGL e alle etichette, perché coincidano.
 */
final class Corpo {
    static final int CIANO = 0xFF7FE8FF, BLU = 0xFF3A8DFF, VERDE = 0xFF8EE6B0;
    static final float GIRO_MS = 20_000f;
    static final float PITCH = (float) Math.toRadians(10);
    static final float DIST = 3.4f;
    static final float R_PEDANA = 0.22f;
    static final float[] LATO = {1, -1, 1, -1};
    static final float[] ALTEZZA_ETICHETTA = {0.93f, 0.68f, 0.50f, 0.22f};

    final float[] vx, vy, vz, quota;
    final byte[] parte;
    final short[] triangoli, spigoli;
    final int[] ancora = new int[4];

    Corpo(Context c) {
        try (InputStream in = c.getResources().openRawResource(R.raw.corpo);
             DataInputStream d = new DataInputStream(new BufferedInputStream(in))) {
            int nv = d.readInt();
            vx = new float[nv];
            vy = new float[nv];
            vz = new float[nv];
            parte = new byte[nv];
            for (int i = 0; i < nv; i++) {
                vx[i] = d.readFloat();
                vy[i] = d.readFloat();
                vz[i] = d.readFloat();
            }
            d.readFully(parte);
            triangoli = new short[d.readInt() * 3];
            for (int i = 0; i < triangoli.length; i++) triangoli[i] = d.readShort();
            spigoli = new short[d.readInt() * 2];
            for (int i = 0; i < spigoli.length; i++) spigoli[i] = d.readShort();
        } catch (Exception e) {
            throw new IllegalStateException("corpo.bin non leggibile", e);
        }
        int nv = vx.length;
        quota = new float[nv];
        for (int p = 0; p < 4; p++) {
            float min = 2, max = -1;
            for (int i = 0; i < nv; i++) {
                if (parte[i] != p) continue;
                min = Math.min(min, vy[i]);
                max = Math.max(max, vy[i]);
            }
            for (int i = 0; i < nv; i++) if (parte[i] == p) quota[i] = (vy[i] - min) / Math.max(0.001f, max - min);
            int scelto = 0;
            float meglio = Float.MAX_VALUE;
            for (int i = 0; i < nv; i++) {
                if (parte[i] != p || (p == 2 || p == 3) && Math.signum(vx[i]) != LATO[p]) continue;
                float costo = Math.abs(vy[i] - ALTEZZA_ETICHETTA[p]) * 4 - LATO[p] * vx[i] * 0.3f - vz[i] * 0.3f;
                if (costo < meglio) {
                    meglio = costo;
                    scelto = i;
                }
            }
            ancora[p] = scelto;
        }
    }

    static float angolo(long ora) {
        return (float) ((ora % (long) GIRO_MS) / GIRO_MS * Math.PI * 2);
    }

    /** Da 0 a 1 in due secondi e mezzo dopo l'arrivo dei dati, rallentando alla fine. */
    static float salita(long arrivo, long ora) {
        if (arrivo < 0) return 0;
        float s = Math.min(1f, (ora - arrivo) / 2500f);
        return 1 - (1 - s) * (1 - s) * (1 - s);
    }

    static float scala(int h) {
        return h * 0.80f;
    }

    static float centroY(int h) {
        return h * 0.47f;
    }

    /** Dove cade sullo schermo il vertice i con l'angolo dato: {x, y}. */
    void proietta(int i, float ang, int w, int h, float[] out) {
        float ca = (float) Math.cos(ang), sa = (float) Math.sin(ang);
        float cp = (float) Math.cos(PITCH), sp = (float) Math.sin(PITCH);
        float x = vx[i], z = vz[i], y = vy[i] - 0.5f;
        float xr = x * ca + z * sa, zr = -x * sa + z * ca;
        float yr = y * cp - zr * sp, zz = y * sp + zr * cp;
        float pr = DIST / (DIST - zz);
        out[0] = w / 2f + xr * scala(h) * pr;
        out[1] = centroY(h) - yr * scala(h) * pr;
    }
}
