package com.cosyhome.tv.tricore;

import com.cosyhome.tv.R;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.widget.TextView;

/**
 * Lo stile di Home Famiglia, perché Jarvis sembri una sua stanza: vetro caldo e scuro con gli angoli tondi,
 * il carattere Outfit, testo color avorio, ambra per le luci, anello bianco sul fuoco.
 */
final class Stile {
    static final int VETRO = 0xE0241F19, BORDO = 0x2EFFFFFF, ANELLO = 0xFFFFFFFF;
    static final int TESTO = 0xFFECE0D7, BIANCO = 0xFFFFFFFF, SOTTO = 0xFFD5C4B3, SPENTO = 0xFF9C8E80;
    static final int AMBRA = 0xFFFFC581, ACCENTO = 0xFFE6A85C, CIELO = 0xFFA1D5FF, ROSSO = 0xFFFF8A80;

    private Stile() {
    }

    static Typeface outfit(Context c) {
        return c.getResources().getFont(R.font.outfit);
    }

    /** Outfit con il peso dato (400 normale, 600 seminero). */
    static void carattere(TextView t, int peso) {
        t.setTypeface(outfit(t.getContext()));
        t.setFontVariationSettings("'wght' " + peso);
        t.setIncludeFontPadding(false);
    }

    /** Il vetro delle schede di Home Famiglia. */
    static GradientDrawable vetro(Context c) {
        float dp = c.getResources().getDisplayMetrics().density;
        GradientDrawable d = new GradientDrawable();
        d.setColor(VETRO);
        d.setStroke(Math.round(dp), BORDO);
        d.setCornerRadius(12 * dp);
        return d;
    }
}
