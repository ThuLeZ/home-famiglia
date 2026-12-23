package com.cosyhome.tv.tricore;

import com.cosyhome.tv.R;

import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;

import java.util.Calendar;
import java.util.Random;

/**
 * Lo sfondo di stagione di Home Famiglia (SeasonBackground), copiato perché Jarvis sia uguale alla Home:
 * nessun paesaggio, solo la stagione in colore e pochi motivi leggeri a filo, un alone e il piede più scuro.
 * Stesse stagioni e stessi colori; di giorno un po' più chiaro, di notte più scuro. Disegnato sul foglio
 * 1920x1080 della Home e scalato allo schermo.
 */
final class Stagione {

    enum Season { CHRISTMAS, HALLOWEEN, SPRING, SUMMER, AUTUMN, WINTER, EASTER }

    static final float W = 1920, H = 1080;

    /** Per stagione: colore in alto a sinistra, in basso a destra, alone, centro dell'alone x e y, colore dei motivi. */
    private static final int[][] TONES = {
            /* CHRISTMAS */ {0xFF0F2A22, 0xFF1C0E12, 0xFF8A6A2A, 1450, 260, 0xFFF3D9A0},
            /* HALLOWEEN */ {0xFF1E0F33, 0xFF0A0610, 0xFFB8561C, 1500, 980, 0xFFFFC08A},
            /* SPRING    */ {0xFF27443A, 0xFF4E3446, 0xFFC7899E, 1500, 250, 0xFFF6DDE6},
            /* SUMMER    */ {0xFF0D3540, 0xFF3A2216, 0xFFC86A2C, 1500, 860, 0xFFFBE2C0},
            /* AUTUMN    */ {0xFF34171A, 0xFF2A1A0E, 0xFFB0602A, 1400, 300, 0xFFF5C98E},
            /* WINTER    */ {0xFF13213A, 0xFF1C2530, 0xFF6E8DB2, 1400, 240, 0xFFE4EEF8},
            /* EASTER    */ {0xFF3A3156, 0xFF3E3A24, 0xFFD9B86A, 1450, 260, 0xFFFFF1D6},
    };

    private Stagione() {
    }

    /** Come Season.at di Home Famiglia: Natale dal 1° dicembre al 6 gennaio, Pasqua, Halloween, poi le stagioni. */
    static Season at(Calendar c) {
        int m = c.get(Calendar.MONTH), d = c.get(Calendar.DAY_OF_MONTH);
        if (m == Calendar.DECEMBER || (m == Calendar.JANUARY && d <= 6)) return Season.CHRISTMAS;
        int days = c.get(Calendar.DAY_OF_YEAR) - easter(c.get(Calendar.YEAR)).get(Calendar.DAY_OF_YEAR);
        if (days >= -6 && days <= 1) return Season.EASTER;
        if (m == Calendar.OCTOBER && d >= 15) return Season.HALLOWEEN;
        if (m >= Calendar.MARCH && m <= Calendar.MAY) return Season.SPRING;
        if (m >= Calendar.JUNE && m <= Calendar.AUGUST) return Season.SUMMER;
        if (m >= Calendar.SEPTEMBER && m <= Calendar.NOVEMBER) return Season.AUTUMN;
        return Season.WINTER;
    }

    static Calendar easter(int y) {
        int a = y % 19, b = y / 100, c = y % 100, d = b / 4, e = b % 4, f = (b + 8) / 25, g = (b - f + 1) / 3;
        int h = (19 * a + b - d - g + 15) % 30, i = c / 4, k = c % 4, l = (32 + 2 * e + 2 * i - h - k) % 7;
        int m = (a + 11 * h + 22 * l) / 451;
        int month = (h + l - 7 * m + 114) / 31, day = (h + l - 7 * m + 114) % 31 + 1;
        Calendar out = Calendar.getInstance();
        out.clear();
        out.set(y, month - 1, day);
        return out;
    }

    /** Lo sfondo sul foglio 1920x1080. light: +0.14 di giorno, -0.22 di notte, 0 all'alba e al tramonto. */
    static void draw(Canvas c, Season season, float light) {
        int[] t = TONES[season.ordinal()];
        int a = shade(t[0], light), b = shade(t[1], light), glow = t[2], ink = t[5];

        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, 0, W * 0.7f, H, a, b, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, W, H, p);
        p.setShader(new RadialGradient(t[3], t[4], 900, new int[]{alpha(glow, 0.42f), alpha(glow, 0f)},
                null, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, W, H, p);
        p.setShader(null);

        switch (season) {
            case CHRISTMAS: bokeh(c, p); break;
            case WINTER: snowflakes(c, p, ink); break;
            case SPRING: blossoms(c, p, ink, 7); break;
            case EASTER: blossoms(c, p, ink, 11); break;
            case SUMMER: waves(c, p, ink); break;
            case AUTUMN: leaves(c, p, ink); break;
            case HALLOWEEN: web(c, p, ink); break;
        }

        p.setShader(new LinearGradient(0, H * 0.45f, 0, H, 0x00000000, 0x8C000000, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, W, H, p);
        p.setShader(new RadialGradient(W / 2, H / 2, W * 0.75f, new int[]{0x00000000, 0x00000000, 0x59000000},
                new float[]{0f, 0.6f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, W, H, p);
        p.setShader(null);
    }

    static int mix(int a, int b, float t) {
        float u = 1 - t;
        return Color.argb(Math.round(Color.alpha(a) * u + Color.alpha(b) * t),
                Math.round(Color.red(a) * u + Color.red(b) * t),
                Math.round(Color.green(a) * u + Color.green(b) * t),
                Math.round(Color.blue(a) * u + Color.blue(b) * t));
    }

    static int alpha(int color, float a) {
        return (Math.round(Math.max(0, Math.min(1, a)) * 255) << 24) | (color & 0xFFFFFF);
    }

    private static int shade(int color, float amount) {
        return amount >= 0 ? mix(color, 0xFFFFFFFF, amount) : mix(color, 0xFF000000, -amount);
    }

    private static void line(Paint p, int color, float alpha, float width) {
        p.setShader(null);
        p.setMaskFilter(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeWidth(width);
        p.setColor(alpha(color, alpha));
    }

    /** Christmas: out-of-focus lights in gold, red and cream, mostly high and to the right. */
    private static void bokeh(Canvas c, Paint p) {
        Random r = new Random(12);
        int[] colors = {0xFFF2C76E, 0xFFD9573F, 0xFFF7E9C8, 0xFFE7A64A};
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 34; i++) {
            float x = 500 + r.nextFloat() * 1500, y = r.nextFloat() * 640;
            float rad = 18 + r.nextFloat() * 60;
            p.setMaskFilter(new BlurMaskFilter(rad * 0.35f, BlurMaskFilter.Blur.NORMAL));
            p.setColor(alpha(colors[i % colors.length], 0.10f + r.nextFloat() * 0.16f));
            c.drawCircle(x, y, rad, p);
        }
        p.setMaskFilter(null);
    }

    /** Winter: a few big six-armed snowflakes in fine line. */
    private static void snowflakes(Canvas c, Paint p, int ink) {
        float[][] flakes = {{1520, 250, 210}, {1080, 120, 90}, {1820, 640, 130}, {760, 420, 60}, {300, 120, 70}};
        for (float[] f : flakes) {
            line(p, ink, 0.10f, f[2] > 100 ? 4 : 3);
            c.save();
            c.translate(f[0], f[1]);
            c.rotate(f[0] % 30);
            float r = f[2];
            for (int k = 0; k < 6; k++) {
                c.drawLine(0, 0, 0, -r, p);
                for (float at : new float[]{0.45f, 0.72f}) {
                    float bl = r * (at == 0.45f ? 0.26f : 0.18f);
                    c.drawLine(0, -r * at, -bl * 0.8f, -r * at - bl, p);
                    c.drawLine(0, -r * at, bl * 0.8f, -r * at - bl, p);
                }
                c.rotate(60);
            }
            c.restore();
        }
        p.setStyle(Paint.Style.FILL);
    }

    /** Spring and Easter: five-petalled blossoms in outline, scattered. */
    private static void blossoms(Canvas c, Paint p, int ink, int n) {
        Random r = new Random(5);
        for (int i = 0; i < n; i++) {
            float x = 620 + r.nextFloat() * 1380, y = 40 + r.nextFloat() * 620, size = 34 + r.nextFloat() * 70;
            line(p, ink, 0.09f + r.nextFloat() * 0.05f, size > 70 ? 3.5f : 2.5f);
            c.save();
            c.translate(x, y);
            c.rotate(r.nextFloat() * 72);
            for (int k = 0; k < 5; k++) {
                c.drawOval(-size * 0.28f, -size, size * 0.28f, -size * 0.18f, p);
                c.rotate(72);
            }
            c.drawCircle(0, 0, size * 0.12f, p);
            c.restore();
        }
        p.setStyle(Paint.Style.FILL);
    }

    /** Summer: long gentle waves across the screen. */
    private static void waves(Canvas c, Paint p, int ink) {
        for (int k = 0; k < 9; k++) {
            float y0 = 120 + k * 68, amp = 14 + k * 2, len = 260 + k * 18;
            line(p, ink, 0.05f + 0.012f * k, 2.5f);
            Path w = new Path();
            w.moveTo(-20, y0);
            for (float x = -20; x <= W + 20; x += 10) {
                w.lineTo(x, y0 + amp * (float) Math.sin((x + k * 90) / len * 2 * Math.PI));
            }
            c.drawPath(w, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    /** Autumn: big leaves in outline, with their veins, turned every which way. */
    private static void leaves(Canvas c, Paint p, int ink) {
        Random r = new Random(9);
        for (int i = 0; i < 8; i++) {
            float x = 700 + r.nextFloat() * 1300, y = 40 + r.nextFloat() * 640, size = 60 + r.nextFloat() * 110;
            line(p, ink, 0.09f + r.nextFloat() * 0.05f, 3f);
            c.save();
            c.translate(x, y);
            c.rotate(r.nextFloat() * 360);
            c.drawPath(leaf(size), p);
            c.drawLine(0, size * 0.25f, 0, -size, p);
            for (int k = 1; k <= 3; k++) {
                float vy = -size * (0.15f + k * 0.2f);
                c.drawLine(0, vy, -size * 0.28f, vy - size * 0.18f, p);
                c.drawLine(0, vy, size * 0.28f, vy - size * 0.18f, p);
            }
            c.restore();
        }
        p.setStyle(Paint.Style.FILL);
    }

    /** A simple leaf pointing up, its stalk at the origin. */
    static Path leaf(float size) {
        Path l = new Path();
        l.moveTo(0, 0);
        l.cubicTo(-size * 0.55f, -size * 0.2f, -size * 0.45f, -size * 0.8f, 0, -size);
        l.cubicTo(size * 0.45f, -size * 0.8f, size * 0.55f, -size * 0.2f, 0, 0);
        l.close();
        return l;
    }

    /** Halloween: a spider's web in the top-right corner and a big pale moon behind it. */
    private static void web(Canvas c, Paint p, int ink) {
        p.setStyle(Paint.Style.FILL);
        p.setShader(new RadialGradient(1500, 300, 260, new int[]{alpha(0xFFF3E3C0, 0.22f), alpha(0xFFF3E3C0, 0f)},
                null, Shader.TileMode.CLAMP));
        c.drawCircle(1500, 300, 260, p);
        p.setShader(null);
        p.setColor(alpha(0xFFF3E3C0, 0.10f));
        c.drawCircle(1500, 300, 140, p);
        line(p, ink, 0.12f, 2.5f);
        float cx = W + 10, cy = -10;
        int spokes = 9;
        for (int k = 0; k < spokes; k++) {
            double a = Math.toRadians(95 + k * 10);
            c.drawLine(cx, cy, cx + (float) Math.cos(a) * 620, cy + (float) Math.sin(a) * 620, p);
        }
        for (int ring = 1; ring <= 6; ring++) {
            float rr = ring * 95;
            Path w = new Path();
            for (int k = 0; k < spokes; k++) {
                double a = Math.toRadians(95 + k * 10);
                float x = cx + (float) Math.cos(a) * rr, y = cy + (float) Math.sin(a) * rr;
                if (k == 0) w.moveTo(x, y);
                else {
                    double m = Math.toRadians(95 + k * 10 - 5);
                    w.quadTo(cx + (float) Math.cos(m) * rr * 0.9f, cy + (float) Math.sin(m) * rr * 0.9f, x, y);
                }
            }
            c.drawPath(w, p);
        }
        p.setStyle(Paint.Style.FILL);
    }
}
