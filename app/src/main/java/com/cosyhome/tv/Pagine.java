package com.cosyhome.tv;

import android.app.Activity;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Il menu in alto, uguale in ogni pagina: Home, Casa, le telecamere e TriCore. OK su una voce apre la sua pagina;
 * le pagine stanno sopra la Home e Indietro ci torna. Si apre una pagina solo con OK, non passandoci sopra:
 * TriCore è pesante e non va acceso per sbaglio.
 */
public final class Pagine {

    public static final int HOME = 0, CASA = 1, ESTERNE = 2, INTERNE = 3, TRICORE = 4;
    private static final String[] NOMI = {"Home", "Casa", "Esterne", "Interne", "TriCore"};
    private static final int CREMA = 0xFFECE0D7, SPENTO = 0xB3ECE0D7, SCURO = 0xFF241F19;

    private Pagine() {
    }

    /** La barra, con la pagina attuale segnata. {@code giu}: dove va il fuoco con giù (null: il più vicino). */
    public static LinearLayout barra(Activity a, int attuale, Runnable giu) {
        float d = a.getResources().getDisplayMetrics().density;
        LinearLayout barra = new LinearLayout(a);
        barra.setOrientation(LinearLayout.HORIZONTAL);
        barra.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable vetro = new GradientDrawable();
        vetro.setColor(0x8C17130F);
        vetro.setCornerRadius(20 * d);
        vetro.setStroke(Math.round(d), 0x33ECE0D7);
        barra.setBackground(vetro);
        int p = Math.round(4 * d);
        barra.setPadding(p, p, p, p);
        for (int i = 0; i < NOMI.length; i++) {
            final int dove = i;
            TextView v = new TextView(a);
            v.setText(NOMI[i]);
            v.setTextSize(14);
            v.setGravity(Gravity.CENTER);
            v.setTypeface(a.getResources().getFont(R.font.outfit));
            v.setFontVariationSettings(i == attuale ? "'wght' 650" : "'wght' 500");
            v.setPadding(Math.round(14 * d), 0, Math.round(14 * d), 0);
            v.setFocusable(true);
            v.setTag(i == attuale ? "attuale" : null);
            colora(v, i == attuale, false, d);
            v.setOnFocusChangeListener((x, f) -> colora((TextView) x, dove == attuale, f, d));
            v.setOnClickListener(x -> vai(a, attuale, dove));
            final boolean primo = i == 0, ultimo = i == NOMI.length - 1;
            v.setOnKeyListener((x, k, e) -> {
                if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
                if (k == KeyEvent.KEYCODE_DPAD_UP) return true;
                if (k == KeyEvent.KEYCODE_DPAD_LEFT) return primo;
                if (k == KeyEvent.KEYCODE_DPAD_RIGHT) return ultimo;
                if (k == KeyEvent.KEYCODE_DPAD_DOWN && giu != null) {
                    giu.run();
                    return true;
                }
                return false;
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, Math.round(30 * d));
            if (i > 0) lp.setMarginStart(Math.round(2 * d));
            barra.addView(v, lp);
        }
        return barra;
    }

    /** La barra in cima a una pagina fatta a FrameLayout, centrata. */
    public static LinearLayout inCima(Activity a, FrameLayout radice, int attuale) {
        return inCima(a, radice, attuale, null);
    }

    /** Come sopra, con dove va il fuoco premendo giù dal menu. */
    public static LinearLayout inCima(Activity a, FrameLayout radice, int attuale, Runnable giu) {
        LinearLayout b = barra(a, attuale, giu);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        lp.topMargin = Math.round(14 * a.getResources().getDisplayMetrics().density);
        radice.addView(b, lp);
        return b;
    }

    /** Il fuoco sulla voce della pagina attuale. */
    public static void fuoco(LinearLayout barra) {
        View v = barra.findViewWithTag("attuale");
        if (v != null) v.requestFocus();
    }

    /** Quanto scende il contenuto di una pagina per far posto alla barra, in dp. */
    public static final int SPAZIO_DP = 40;

    private static void colora(TextView v, boolean attuale, boolean fuoco, float d) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(16 * d);
        if (fuoco) {
            g.setColor(0xFFFFFFFF);
            v.setTextColor(SCURO);
        } else if (attuale) {
            g.setColor(0x40E6A85C);
            g.setStroke(Math.round(d), 0x80E6A85C);
            v.setTextColor(CREMA);
        } else {
            g.setColor(0);
            v.setTextColor(SPENTO);
        }
        v.setBackground(g);
    }

    private static void vai(Activity a, int attuale, int dove) {
        if (dove == attuale) return;
        Class<?> c = dove == CASA ? com.cosyhome.tv.casa.MainActivity.class
                : dove == TRICORE ? com.cosyhome.tv.tricore.StatoActivity.class
                : dove == ESTERNE ? com.cosyhome.tv.camere.EsterneActivity.class
                : dove == INTERNE ? com.cosyhome.tv.camere.InterneActivity.class : null;
        if (c != null) {
            a.startActivity(new Intent(a, c).putExtra("pagine.fuoco", true).addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION));
        }
        // Una pagina sola sopra la Home: chi la lascia si chiude, e Indietro torna sempre alla Home.
        if (attuale != HOME) {
            a.finish();
            a.overridePendingTransition(0, 0);
        }
    }
}
