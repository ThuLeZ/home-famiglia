package com.cosyhome.tv.casa;

import com.cosyhome.tv.R;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * La mappa di un piano in stile olografico: stanze a linee azzurre luminose, ambra con una luce accesa, rosso
 * pulsante con una finestra aperta, mirini agli angoli della stanza scelta e una linea di scansione lenta.
 * Le frecce passano da una stanza all'altra (oltre il bordo la freccia esce dalla mappa), OK apre i comandi.
 */
final class MappaView extends View {
    interface Scelta {
        /** La selezione è cambiata (aggiornare il pannello della stanza). */
        void selezionata(String area);

        /** OK sulla stanza. */
        void aperta(String area);

        /** Freccia oltre l'ultima stanza in quella direzione: true se il fuoco è andato altrove. */
        boolean bordo(int dx, int dy);
    }

    /** Colori di Home Famiglia: avorio per i muri, ambra per le luci, rosso tenue per le finestre aperte. */
    static final int CIANO = Stile.TESTO;
    static final int AMBRA = Stile.AMBRA;
    static final int ROSSO = 0xFFE5574F;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final float dp;
    private final Typeface condensato;
    private Pianta.Piano piano;
    private List<Ha.Entity> entita = new ArrayList<>();
    private Map<String, String> stanze;
    private String scelta;
    private Scelta ascolto;

    MappaView(Context c) {
        super(c);
        dp = c.getResources().getDisplayMetrics().density;
        condensato = Stile.outfit(c);
        setFocusable(true);
        setFocusableInTouchMode(true);
    }

    void mostra(Pianta.Piano piano, List<Ha.Entity> entita, Map<String, String> stanze, String scelta, Scelta ascolto) {
        this.piano = piano;
        this.entita = entita;
        this.stanze = stanze;
        this.scelta = scelta;
        this.ascolto = ascolto;
        invalidate();
    }

    @Override
    protected void onFocusChanged(boolean gain, int direction, android.graphics.Rect previous) {
        super.onFocusChanged(gain, direction, previous);
        invalidate();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        int dx = 0, dy = 0;
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_LEFT: dx = -1; break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: dx = 1; break;
            case KeyEvent.KEYCODE_DPAD_UP: dy = -1; break;
            case KeyEvent.KEYCODE_DPAD_DOWN: dy = 1; break;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                if (scelta != null && ascolto != null) ascolto.aperta(scelta);
                return true;
            default:
                return super.onKeyDown(keyCode, event);
        }
        String nuova = piano == null ? null : Pianta.vicina(piano, scelta, dx, dy);
        if (nuova == null) {
            // Al bordo: il fuoco va dove ci si aspetta (pannello a destra, piani in alto), mai a caso.
            if (ascolto != null && ascolto.bordo(dx, dy)) return true;
            return true;
        }
        scelta = nuova;
        invalidate();
        if (ascolto != null) ascolto.selezionata(nuova);
        return true;
    }

    /** Muri e arredi del piano disegnati una volta in un'immagine, con l'alone; si rifà solo se cambiano piano o misure. */
    private android.graphics.Bitmap pianta;
    private String chiavePianta;

    private android.graphics.Bitmap pianta(int indice, float minX, float minY, float scale, float ox, float oy) {
        String chiave = indice + ":" + getWidth() + "x" + getHeight();
        if (pianta != null && chiave.equals(chiavePianta)) return pianta;
        pianta = android.graphics.Bitmap.createBitmap(getWidth(), getHeight(), android.graphics.Bitmap.Config.ARGB_8888);
        chiavePianta = chiave;
        Canvas b = new Canvas(pianta);
        Pianta.Piano pp = Pianta.piano(indice);
        int[] muri = pp.muri, arredi = pp.arredi;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0x12ECE0D7);
        disegna(b, arredi, p, minX, minY, scale, ox, oy);
        p.setColor(0x66000000);
        p.setMaskFilter(new android.graphics.BlurMaskFilter(4 * dp, android.graphics.BlurMaskFilter.Blur.OUTER));
        muri(b, muri, p, minX, minY, scale, ox, oy);
        p.setMaskFilter(null);
        p.setColor(0xFFD9CCBF);
        muri(b, muri, p, minX, minY, scale, ox, oy);
        return pianta;
    }

    /** I muri, più sottili del disegno originale: lo spessore scende al 40%, sulla stessa linea di mezzo. */
    private void muri(Canvas b, int[] q, Paint p, float minX, float minY, float scale, float ox, float oy) {
        for (int i = 0; i + 3 < q.length; i += 4) {
            float l = ox + (q[i] - minX) * scale, t = oy + (q[i + 1] - minY) * scale;
            float rr = ox + (q[i + 2] - minX) * scale, bb = oy + (q[i + 3] - minY) * scale;
            float w = rr - l, h = bb - t;
            if (w <= h) {
                float n = sottile(w), cx = (l + rr) / 2f;
                b.drawRect(cx - n / 2f, t, cx + n / 2f, bb, p);
            } else {
                float n = sottile(h), cy = (t + bb) / 2f;
                b.drawRect(l, cy - n / 2f, rr, cy + n / 2f, p);
            }
        }
    }

    static float sottile(float spessore, float minimo) {
        return Math.min(spessore, Math.max(minimo, spessore * 0.4f));
    }

    private float sottile(float spessore) {
        return sottile(spessore, 1.5f * dp);
    }

    private void disegna(Canvas b, int[] q, Paint p, float minX, float minY, float scale, float ox, float oy) {
        for (int i = 0; i + 3 < q.length; i += 4) {
            b.drawRect(ox + (q[i] - minX) * scale, oy + (q[i + 1] - minY) * scale,
                    ox + (q[i + 2] - minX) * scale, oy + (q[i + 3] - minY) * scale, p);
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        if (piano == null || getWidth() == 0) return;
        if (piano.stanze.isEmpty()) {
            // La pianta arriva con adb (pianta.json): finché manca, solo una riga al posto della mappa.
            Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
            t.setColor(0xB3ECE0D7);
            t.setTextSize(16 * dp);
            t.setTextAlign(Paint.Align.CENTER);
            c.drawText("Pianta della casa non ancora caricata", getWidth() / 2f, getHeight() / 2f, t);
            return;
        }
        long t = SystemClock.uptimeMillis();
        float pulse = (float) (0.55 + 0.45 * Math.sin(t / 380.0));
        int indice = Math.max(0, Pianta.PIANI.indexOf(piano));
        int[] muri = piano.muri;
        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = 0, maxY = 0;
        for (Pianta.Stanza s : piano.stanze) {
            minX = Math.min(minX, s.x1);
            minY = Math.min(minY, s.y1);
            maxX = Math.max(maxX, s.x2);
            maxY = Math.max(maxY, s.y2);
        }
        for (int i = 0; i + 3 < muri.length; i += 4) {
            minX = Math.min(minX, muri[i]);
            minY = Math.min(minY, muri[i + 1]);
            maxX = Math.max(maxX, muri[i + 2]);
            maxY = Math.max(maxY, muri[i + 3]);
        }
        float pad = 26 * dp;
        float scale = Math.min((getWidth() - 2 * pad) / (maxX - minX), (getHeight() - 2 * pad) / (maxY - minY));
        float ox = (getWidth() - (maxX - minX) * scale) / 2f;
        float oy = (getHeight() - (maxY - minY) * scale) / 2f;
        float left = ox - 14 * dp, top = oy - 14 * dp;
        float right = ox + (maxX - minX) * scale + 14 * dp, bottom = oy + (maxY - minY) * scale + 14 * dp;

        line.setPathEffect(null);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(1.5f * dp);

        // 1. Luce nelle stanze: ambra se c'è una luce accesa, rosso che pulsa con una finestra aperta
        List<Pianta.Riassunto> info = new ArrayList<>();
        boolean pulsa = false;
        fill.setStyle(Paint.Style.FILL);
        for (Pianta.Stanza s : piano.stanze) {
            stanza(s, minX, minY, scale, ox, oy);
            Pianta.Riassunto ri = Pianta.riassunto(Pianta.della(s.area, entita, stanze));
            info.add(ri);
            boolean sel = s.area != null && s.area.equals(scelta);
            fill.setShader(null);
            if (ri.accesa) {
                fill.setColor(sel ? 0x73E6A85C : 0x52E6A85C);
            } else if (ri.allarme) {
                pulsa = true;
                fill.setColor(((int) (70 * pulse) << 24) | (ROSSO & 0xFFFFFF));
            } else {
                fill.setColor(sel ? 0x26FFFFFF : 0x0AFFFFFF);
            }
            c.drawRect(r, fill);
            fill.setShader(null);
        }

        // 2. La planimetria vera: muri luminosi e arredi in trasparenza
        c.drawBitmap(pianta(indice, minX, minY, scale, ox, oy), 0, 0, null);

        // 3. Esterni tratteggiati, stanza scelta con i mirini, poi i testi
        for (int k = 0; k < piano.stanze.size(); k++) {
            Pianta.Stanza s = piano.stanze.get(k);
            Pianta.Riassunto ri = info.get(k);
            stanza(s, minX, minY, scale, ox, oy);
            boolean sel = s.area != null && s.area.equals(scelta);
            boolean corridoio = s.area == null;
            if (s.fuori) {
                line.setPathEffect(new DashPathEffect(new float[]{8 * dp, 6 * dp}, 0));
                line.setStrokeWidth(1.3f * dp);
                line.setColor(0x66ECE0D7);
                c.drawRect(r, line);
                line.setPathEffect(null);
            }
            if (sel) {
                // La stanza scelta: l'anello bianco con gli angoli tondi delle schede di Home Famiglia
                line.setStrokeWidth((isFocused() ? 3f : 2f) * dp);
                line.setColor(isFocused() ? 0xFFFFFFFF : 0x99FFFFFF);
                c.drawRoundRect(r.left + 3 * dp, r.top + 3 * dp, r.right - 3 * dp, r.bottom - 3 * dp, 10 * dp, 10 * dp, line);
            }
            float w = r.width() - 22 * dp;
            float x = r.left + 12 * dp;
            float y = r.top + 24 * dp;
            peso(600);
            String nome = Pianta.nome(s);
            float ns = 14;
            text.setLetterSpacing(0f);
            text.setTextSize(ns * dp);
            while (ns > 9 && larghezzaParola(nome) > w) {
                ns -= 0.5f;
                text.setTextSize(ns * dp);
                text.setLetterSpacing(0f);
            }
            if (larghezzaParola(nome) > w) {
                // Stanza stretta: margine più piccolo e un filo di carattere in meno, così il nome entra intero.
                x = r.left + 5 * dp;
                w = r.width() - 8 * dp;
                while (ns > 8 && larghezzaParola(nome) > w) {
                    ns -= 0.5f;
                    text.setTextSize(ns * dp);
                }
            }
            text.setColor(corridoio ? 0x99D5C4B3 : 0xFFFFFFFF);
            text.setShadowLayer(6 * dp, 0, 0, 0xFF000000);
            for (String parte : aCapo(nome, w)) {
                if (y > r.bottom - 4 * dp) break;
                c.drawText(parte, x, y, text);
                y += (ns + 2) * dp;
            }
            text.setLetterSpacing(0.02f);
            for (String riga : ri.righe) {
                boolean temp = riga.endsWith("°");
                peso(temp ? 300 : 500);
                text.setTextSize((temp ? 22 : 12.5f) * dp);
                float ts = 22;
                while (temp && ts > 12 && text.measureText(riga) > w) {
                    ts -= 1;
                    text.setTextSize(ts * dp);
                }
                text.setColor(temp ? 0xFFFFFFFF : riga.contains("inestr") ? Stile.ROSSO : riga.contains("luc") ? AMBRA : Stile.SOTTO);
                // Stanze strette: la forma corta ("1 luce", "Tapp. su"), poi un carattere un po' più piccolo
                String mostra = !temp && text.measureText(riga) > w ? Pianta.corta(riga) : riga;
                float rs = 12.5f;
                while (!temp && rs > 10.5f && larghezzaParola(mostra) > w) {
                    rs -= 0.5f;
                    text.setTextSize(rs * dp);
                }
                if (temp) y += 6 * dp;
                for (String parte : aCapo(mostra, w)) {
                    if (y > r.bottom - 6 * dp) break;
                    c.drawText(parte, x, y, text);
                    y += (temp ? 6 : 15) * dp;
                }
                if (temp) y += 12 * dp;
            }
            text.clearShadowLayer();
        }

        // Si ridisegna da sola solo mentre una finestra aperta pulsa; il resto cambia con i dati o con le frecce.
        if (pulsa && isShown()) postInvalidateDelayed(80);
    }

    /** Outfit al peso dato. Paint salta le impostazioni uguali alle ultime, quindi prima si azzerano. */
    private void peso(int wght) {
        // Ogni peso si prepara una volta sola: rifarlo a ogni disegno costava centinaia di ms sulle Philips.
        android.graphics.Typeface t = pesi.get(wght);
        if (t == null) {
            text.setFontVariationSettings(null);
            text.setTypeface(condensato);
            text.setFontVariationSettings("'wght' " + wght);
            pesi.put(wght, text.getTypeface());
            return;
        }
        text.setTypeface(t);
    }

    private final java.util.Map<Integer, android.graphics.Typeface> pesi = new java.util.HashMap<>();

    /** Mette in r il rettangolo della stanza sullo schermo. */
    private void stanza(Pianta.Stanza s, float minX, float minY, float scale, float ox, float oy) {
        r.set(ox + (s.x1 - minX) * scale, oy + (s.y1 - minY) * scale, ox + (s.x2 - minX) * scale, oy + (s.y2 - minY) * scale);
    }

    private float larghezzaParola(String s) {
        float m = 0;
        for (String p : s.split(" ")) m = Math.max(m, text.measureText(p));
        return m;
    }

    /** Quattro angoli a L intorno al rettangolo. */
    private void mirini(Canvas c, float l, float t, float rr, float b, float len) {
        c.drawLine(l, t, l + len, t, line);
        c.drawLine(l, t, l, t + len, line);
        c.drawLine(rr, t, rr - len, t, line);
        c.drawLine(rr, t, rr, t + len, line);
        c.drawLine(l, b, l + len, b, line);
        c.drawLine(l, b, l, b - len, line);
        c.drawLine(rr, b, rr - len, b, line);
        c.drawLine(rr, b, rr, b - len, line);
    }

    /** Divide il testo in righe larghe al più max (una parola troppo lunga viene accorciata). */
    private List<String> aCapo(String s, float max) {
        List<String> out = new ArrayList<>();
        String cur = "";
        for (String parola : s.split(" ")) {
            String prova = cur.isEmpty() ? parola : cur + " " + parola;
            if (text.measureText(prova) <= max || cur.isEmpty()) {
                cur = prova;
            } else {
                out.add(taglia(cur, max));
                cur = parola;
            }
        }
        if (!cur.isEmpty()) out.add(taglia(cur, max));
        return out;
    }

    private String taglia(String s, float max) {
        if (text.measureText(s) <= max) return s;
        while (s.length() > 1 && text.measureText(s + "…") > max) s = s.substring(0, s.length() - 1);
        return s + "…";
    }
}
