package com.cosyhome.tv.tricore;

import com.cosyhome.tv.R;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;

import java.util.Calendar;

/**
 * Fondo della pagina: lo stesso sfondo di stagione di Home Famiglia ({@link Stagione}), con la luce dell'ora decisa
 * come nella Home ({@link Sole}). Fermo, senza effetti. Disegnato una volta in un'immagine e rifatto solo se cambiano
 * stagione, momento del giorno o misure; ogni minuto controlla se sono cambiati, così segue la Home anche a pagina aperta.
 */
final class HudSfondo extends View {
    private Bitmap foglio;
    private String chiave;

    HudSfondo(Context c) {
        super(c);
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        Calendar ora = Calendar.getInstance();
        Stagione.Season s = Stagione.at(ora);
        float luce = Sole.luce(Sole.fase(ora.getTimeInMillis(), s));
        String k = s + ":" + luce + ":" + w + "x" + h;
        if (foglio == null || !k.equals(chiave)) {
            foglio = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas b = new Canvas(foglio);
            b.scale(w / Stagione.W, h / Stagione.H);
            Stagione.draw(b, s, luce);
            chiave = k;
        }
        c.drawBitmap(foglio, 0, 0, null);
        postInvalidateDelayed(60_000);
    }
}
