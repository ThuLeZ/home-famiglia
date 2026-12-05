package com.cosyhome.tv;

import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.RectF;

import java.util.Random;

/**
 * Rolling hills, Tuscan style: ridges fading into the sky, an avenue of cypresses up to a farmhouse
 * with a dovecote tower, an umbrella pine, vines on the near slope.
 */
final class HillsLand extends Land {

    private static final float HOUSE_X = 1470, HOUSE_BASE = 694, HOUSE_SCALE = 1.3f;

    private final Path mountains = Scene.curve(0, 600,
            160, 562, 300, 586, 420, 572, 560, 554, 660, 600, 820, 592,
            980, 584, 1080, 546, 1240, 560, 1400, 574, 1520, 538, 1700, 564, 1800, 578, 1870, 570, 1920, 574);
    private final Path far = Scene.curve(0, 650,
            220, 612, 420, 628, 640, 646, 860, 664, 1040, 612, 1280, 618, 1500, 624, 1700, 660, 1920, 640);
    private final Path mid = Scene.curve(0, 716,
            260, 680, 520, 700, 760, 722, 1000, 744, 1240, 680, 1480, 690, 1680, 698, 1820, 708, 1920, 700);
    private final Path near = Scene.curve(0, 830,
            300, 784, 640, 798, 900, 822, 1160, 846, 1440, 792, 1700, 798, 1800, 800, 1880, 808, 1920, 812);
    private final Path front = Scene.curve(0, 940,
            400, 900, 800, 918, 1100, 936, 1400, 954, 1700, 914, 1920, 922);

    HillsLand() {
        super(Kind.HILLS);
        smokeX = hx(1512);
        smokeY = hy(616);
        treeX = 1372;
        treeBase = 706;
        treeH = 190;
        candles = new float[][]{{1296, 700, 26}, {1350, 692, 38}, {1408, 704, 22}};
        eaveX0 = hx(1466);
        eaveX1 = hx(1585);
        eaveY = hy(648);
        skyline = new float[]{0, 600, 420, 572, 1080, 552, 1240, 560, 1520, 545, 1920, 574};
    }

    /** Where a point of the farmhouse drawing lands once the house is scaled up. */
    private static float hx(float x) {
        return HOUSE_X + 70 + (x - HOUSE_X - 70) * HOUSE_SCALE;
    }

    private static float hy(float y) {
        return HOUSE_BASE + (y - HOUSE_BASE) * HOUSE_SCALE;
    }

    @Override
    float lowSunY(float x) {
        return 612;
    }

    @Override
    void draw(Scene s, Canvas c) {
        Scene.Palette pal = s.pal;
        int haze = pal.s3;
        // Far to near, each layer a little less veiled by the air between it and us.
        int mountain = Scene.mix(pal.h1, haze, 0.62f), l1 = Scene.mix(pal.h1, haze, 0.3f), l2 = pal.h1,
                l3 = Scene.mix(pal.h2, pal.h3, 0.15f), l4 = pal.h3;
        s.hill(c, mountains, mountain, 560, 720);
        s.texture(c, mountains, new RectF(0, 540, 1920, 720), mountain, 1, 3);
        s.hill(c, far, l1, 615, 760);
        patchwork(s, c, l1);
        s.texture(c, far, new RectF(0, 600, 1920, 780), l1, 2, 4);
        int cypress = Scene.mix(pal.h3, 0xFF0E1A12, s.night() ? 0.3f : 0.55f);
        int farCypress = Scene.mix(cypress, haze, 0.45f);
        s.cypress(c, 404, 634, 34, farCypress);
        s.cypress(c, 422, 633, 40, farCypress);
        s.cypress(c, 441, 634, 30, farCypress);
        s.cypress(c, 1006, 634, 32, farCypress);
        s.cypress(c, 1024, 632, 38, farCypress);

        s.hill(c, mid, l2, 680, 820);
        s.texture(c, mid, new RectF(0, 670, 1920, 860), l2, 3, 6);
        olives(s, c, l2);
        s.houseGlow(c, HOUSE_X + 70, HOUSE_BASE - 20, 170);
        // The white road winding up through the avenue.
        Path road = new Path();
        road.moveTo(1040, 760);
        road.cubicTo(1180, 744, 1300, 730, 1380, 716);
        road.cubicTo(1420, 709, 1450, 703, 1470, 698);
        s.stroke(c, road, Scene.alpha(Scene.mix(l2, 0xFFFFFFFF, s.night() ? 0.06f : 0.28f), 0.7f), 7);
        s.umbrellaPine(c, 800, 724, 1f, Scene.mix(cypress, l2, 0.12f));
        farmhouse(s, c);
        // The avenue: a cypress on each side of the road along the ridge, smaller as it nears the
        // farmhouse. Far ones first, so the nearer ones stand in front of them.
        for (int i = 7; i >= 0; i--) {
            float t = i / 7f;
            float x = 1110 + 330 * t, y = 742 - 40 * t;
            float hgt = 76 - 30 * t;
            s.cypress(c, x, y - 8 + 4 * t, hgt, cypress);
            s.cypress(c, x + 14, y + 10 - 6 * t, hgt * 1.06f, cypress);
        }
        s.cypress(c, 1668, 704, 70, cypress);
        s.cypress(c, 1690, 706, 54, cypress);
        guests(s, c, 1780, 720, 1f);

        s.hill(c, near, l3, 790, 980);
        s.texture(c, near, new RectF(0, 780, 1920, 1000), l3, 4, 9);
        s.rows(c, near, Scene.mix(l3, pal.h3, 0.5f), 0.22f);
        s.easterFlowers(c, mid, new RectF(0, 680, 1920, 860), 61, 700);
        s.easterFlowers(c, near, new RectF(0, 790, 1920, 1000), 62, 900);
        bales(s, c);
        s.hill(c, front, l4, 910, 1080);
        s.texture(c, front, new RectF(0, 890, 1920, 1100), l4, 5, 12);
    }

    /** Fields on the far ridge in different crops, Val d'Orcia style, softened by the haze. */
    private void patchwork(Scene s, Canvas c, int base) {
        if (s.season == Season.HALLOWEEN) return;
        int[] crops = s.snowy() ? new int[]{0xFFE8EEF2, 0xFFD8E0E6} : s.season == Season.SUMMER || s.season == Season.AUTUMN
                ? new int[]{0xFFD8B866, 0xFFB89A5A, 0xFF9AA060} : new int[]{0xFF9CC46A, 0xFFC4D07A, 0xFF7EAA58};
        c.save();
        c.clipPath(far);
        Random r = new Random(9);
        for (int i = 0; i < 14; i++) {
            float x = i * 140 + r.nextFloat() * 40, w = 110 + r.nextFloat() * 90, y = 640 + r.nextFloat() * 40;
            Path p = new Path();
            p.moveTo(x, y + 30);
            p.lineTo(x + w * 0.2f, y - 10 - r.nextFloat() * 20);
            p.lineTo(x + w, y - 4);
            p.lineTo(x + w * 0.9f, y + 50);
            p.close();
            s.fill(c, p, Scene.alpha(s.hazed(s.lit(crops[r.nextInt(crops.length)]), 0.4f), 0.55f));
        }
        c.restore();
    }

    /** An olive grove on the middle slope: rows of small grey-green crowns. */
    private void olives(Scene s, Canvas c, int ground) {
        if (s.season == Season.HALLOWEEN) return;
        int olive = s.lit(s.snowy() ? 0xFF8A9488 : 0xFF7E8E66);
        Random r = new Random(13);
        // Three staggered rows, the nearer trees bigger: soft rounded crowns on short dark trunks.
        for (int row = 0; row < 3; row++) {
            float size = 7 + row * 2.5f;
            for (int k = 0; k < 11; k++) {
                float x = 150 + k * 44 + (row % 2) * 22 + r.nextFloat() * 8, y = 712 + row * 16;
                s.paint.setColor(s.lit(0xFF4A3E32));
                c.drawRect(x - 1, y - 2, x + 1, y + size * 0.4f, s.paint);
                s.fill(c, Scene.oval(x + 3, y + size * 0.45f, size * 0.9f, size * 0.22f), Scene.alpha(0xFF000000, 0.12f));
                s.dabs(c, r, null, new RectF(x - size, y - size * 1.4f, x + size, y), 9,
                        new int[]{olive, Scene.mix(olive, 0xFFFFFFFF, 0.18f), Scene.mix(olive, 0xFF000000, 0.12f)},
                        size * 0.35f, size * 0.6f);
            }
        }
    }

    /** Round hay bales on the near field, from summer to autumn. */
    private void bales(Scene s, Canvas c) {
        if (s.season != Season.SUMMER && s.season != Season.AUTUMN) return;
        int hay = s.lit(0xFFD9B864);
        float[][] at = {{260, 842, 16}, {330, 848, 18}, {420, 838, 14}, {610, 846, 17}, {690, 852, 15}};
        for (float[] b : at) {
            s.fill(c, Scene.oval(b[0] + 4, b[1] + b[2] * 0.8f, b[2] * 1.1f, b[2] * 0.25f), Scene.alpha(0xFF000000, 0.18f));
            s.fill(c, Scene.oval(b[0], b[1], b[2] * 1.15f, b[2]), hay);
            s.fill(c, Scene.oval(b[0] - b[2] * 0.55f, b[1], b[2] * 0.45f, b[2] * 0.9f), Scene.mix(hay, 0xFF000000, 0.15f));
        }
    }

    /** A long stone house, a dovecote tower, a low barn, terracotta roofs. */
    private void farmhouse(Scene s, Canvas c) {
        int stone = s.lit(0xFFEAD7B5), roof = s.lit(0xFFB8623C);
        if (s.season == Season.HALLOWEEN) {
            stone = 0xFF2C2238;
            roof = 0xFF1C1428;
        }
        int shade = Scene.mix(stone, 0xFF000000, 0.22f);
        float x = HOUSE_X, b = HOUSE_BASE;
        c.save();
        c.scale(HOUSE_SCALE, HOUSE_SCALE, x + 70, b);
        s.paint.setColor(stone);
        c.drawRect(x, b - 48, x + 112, b, s.paint);
        s.roof(c, x - 8, b - 46, x + 120, b - 70, roof);
        s.paint.setColor(Scene.mix(stone, 0xFF000000, 0.1f));
        c.drawRect(1512 - 6, 616, 1512 + 6, b - 58, s.paint);
        s.paint.setColor(stone);
        c.drawRect(x + 104, b - 96, x + 146, b, s.paint);
        s.paint.setColor(shade);
        c.drawRect(x + 132, b - 96, x + 146, b, s.paint);
        s.roof(c, x + 98, b - 94, x + 152, b - 114, roof);
        s.paint.setColor(shade);
        c.drawRect(x - 46, b - 26, x, b, s.paint);
        s.roof(c, x - 52, b - 24, x + 2, b - 36, roof);
        for (int i = 0; i < 3; i++) s.window(c, x + 16 + i * 32, b - 34, x + 26 + i * 32, b - 20);
        s.window(c, x + 116, b - 78, x + 124, b - 64);
        s.paint.setColor(Scene.mix(stone, 0xFF000000, 0.45f));
        c.drawRect(x + 112, b - 22, x + 126, b, s.paint);
        c.drawCircle(x + 119, b - 22, 7, s.paint);
        c.restore();
    }
}
