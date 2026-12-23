package com.cosyhome.tv.tricore;

import com.cosyhome.tv.R;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;
import android.widget.FrameLayout;

/**
 * L'ologramma di TriCore: il corpo che gira lo disegna {@link OlogrammaGL} con la scheda grafica; qui sotto la luce
 * blu che sale dalla pedana e il disco scuro (fermi, disegnati una volta), e le etichette dei livelli con le linee
 * che seguono la loro parte mentre il corpo gira. La testa è il sonno, il busto il recupero, le braccia l'HRV, le
 * gambe la forma.
 */
final class OlogrammaView extends FrameLayout {
    private static final String[] NOMI = {"Sonno", "Recupero", "HRV", "Forma"};

    private final Corpo corpo;
    private final OlogrammaGL gl;
    private final float[] livelli = {Float.NaN, Float.NaN, Float.NaN, Float.NaN};
    private final String[] testi = {"n/d", "n/d", "n/d", "n/d"};
    private final int[] colori = {Corpo.CIANO, Corpo.CIANO, Corpo.CIANO, Corpo.CIANO};
    private long arrivo = -1;

    OlogrammaView(Context c) {
        super(c);
        corpo = new Corpo(c);
        addView(new Sotto(c));
        gl = new OlogrammaGL(c, corpo);
        addView(gl);
    }

    void onResume() {
        gl.onResume();
    }

    void onPause() {
        gl.onPause();
    }

    void setLivelli(Stato.Livelli l) {
        double[] v = {l.sonno, l.recupero, l.hrv, l.forma};
        String[] t = {l.testoSonno, l.testoRecupero, l.testoHrv, l.testoForma};
        for (int i = 0; i < 4; i++) {
            livelli[i] = (float) v[i];
            testi[i] = t[i];
            colori[i] = Double.isNaN(v[i]) ? Corpo.CIANO : v[i] >= 0.66 ? Corpo.VERDE : v[i] >= 0.33 ? Stile.AMBRA : Stile.ROSSO;
        }
        if ("VERDE".equals(l.semaforo)) colori[1] = Corpo.VERDE;
        else if ("GIALLO".equals(l.semaforo)) colori[1] = Stile.AMBRA;
        else if ("ROSSO".equals(l.semaforo)) colori[1] = Stile.ROSSO;
        arrivo = SystemClock.uptimeMillis();
        gl.setLivelli(livelli, colori);
    }

    /** Quello che sta sotto il corpo: luce e disco in un'immagine fatta una volta, poi le etichette. */
    private final class Sotto extends View {
        private final Paint linea = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pieno = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint testo = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint numero = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float dp;
        private final float[] punto = new float[2];
        private Bitmap fondo;

        Sotto(Context c) {
            super(c);
            dp = c.getResources().getDisplayMetrics().density;
            linea.setStyle(Paint.Style.STROKE);
            linea.setStrokeCap(Paint.Cap.ROUND);
            Typeface outfit = Stile.outfit(c);
            testo.setTypeface(outfit);
            testo.setFontVariationSettings("'wght' 500");
            testo.setLetterSpacing(0.08f);
            testo.setColor(Stile.SOTTO);
            testo.setTextSize(13 * dp);
            numero.setTypeface(outfit);
            numero.setFontVariationSettings("'wght' 600");
            numero.setColor(Stile.BIANCO);
            numero.setTextSize(24 * dp);
        }

        @Override
        protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            if (w == 0 || h == 0) return;
            if (fondo == null || fondo.getWidth() != w || fondo.getHeight() != h) fondo = fondo(w, h);
            c.drawBitmap(fondo, 0, 0, null);
            long ora = SystemClock.uptimeMillis();
            float ang = Corpo.angolo(ora);
            float salita = Corpo.salita(arrivo, ora);
            for (int p = 0; p < 4; p++) etichetta(c, p, ang, salita, w, h);
            postInvalidateDelayed(33);
        }

        private Bitmap fondo(int w, int h) {
            Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            float scala = Corpo.scala(h);
            float cp = (float) Math.cos(Corpo.PITCH), sp = (float) Math.sin(Corpo.PITCH);
            float ox = w / 2f, cy = Corpo.centroY(h) + 0.505f * cp * scala;
            float rx = Corpo.R_PEDANA * scala, ry = Corpo.R_PEDANA * sp * scala;
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setShader(new RadialGradient(ox, cy, rx * 1.4f, new int[]{Stagione.alpha(Corpo.BLU, 0.40f), Stagione.alpha(Corpo.BLU, 0f)},
                    null, Shader.TileMode.CLAMP));
            c.drawOval(ox - rx * 1.4f, cy - ry * 2f, ox + rx * 1.4f, cy + ry * 2f, p);
            // La luce che sale dai piedi, più forte in basso e al centro.
            p.setShader(new LinearGradient(0, cy, 0, cy - scala * 0.8f,
                    Stagione.alpha(Corpo.BLU, 0.32f), Stagione.alpha(Corpo.BLU, 0f), Shader.TileMode.CLAMP));
            c.drawOval(ox - rx, cy - scala * 0.8f, ox + rx, cy + ry, p);
            p.setShader(null);
            p.setColor(0xB0060A12);
            c.drawOval(ox - rx * 1.06f, cy - ry * 1.06f, ox + rx * 1.06f, cy + ry * 1.06f, p);
            return b;
        }

        private void etichetta(Canvas c, int p, float ang, float salita, int w, int h) {
            corpo.proietta(corpo.ancora[p], ang, w, h, punto);
            float ax = punto[0], ay = punto[1];
            float lato = Corpo.LATO[p];
            float tx = lato > 0 ? w - 16 * dp : 16 * dp;
            float gomito = lato > 0 ? w - 84 * dp : 84 * dp;
            int colore = Float.isNaN(livelli[p]) ? Corpo.CIANO : colori[p];
            linea.setStrokeWidth(1f * dp);
            linea.setColor(Stagione.alpha(colore, 0.65f));
            c.drawLine(ax, ay, gomito, ay, linea);
            c.drawLine(gomito, ay, tx, ay, linea);
            pieno.setColor(colore);
            c.drawCircle(ax, ay, 3 * dp, pieno);
            testo.setTextAlign(lato > 0 ? Paint.Align.RIGHT : Paint.Align.LEFT);
            numero.setTextAlign(testo.getTextAlign());
            c.drawText(NOMI[p].toUpperCase(), tx, ay - 34 * dp, testo);
            c.drawText(testi[p], tx, ay - 8 * dp, numero);
            float bw = 72 * dp, x0 = lato > 0 ? tx - bw : tx;
            linea.setStrokeWidth(3 * dp);
            linea.setColor(0x33FFFFFF);
            c.drawLine(x0, ay + 10 * dp, x0 + bw, ay + 10 * dp, linea);
            if (!Float.isNaN(livelli[p]) && livelli[p] > 0) {
                linea.setColor(colore);
                float l = bw * livelli[p] * salita;
                if (lato > 0) c.drawLine(tx - l, ay + 10 * dp, tx, ay + 10 * dp, linea);
                else c.drawLine(tx, ay + 10 * dp, tx + l, ay + 10 * dp, linea);
            }
        }
    }
}
