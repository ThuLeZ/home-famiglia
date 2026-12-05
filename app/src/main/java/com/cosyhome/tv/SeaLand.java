package com.cosyhome.tv;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The sea, as a Mediterranean coast: across the gulf, ranges of mountains fading into the haze;
 * on the right a village of pastel houses climbing a green hill to a church with a majolica dome,
 * lemon terraces, a Saracen tower on a rock in the water. Painted with grain, brush dabs and strokes.
 * Each frame the sea glitters, boats cross, gulls glide by day and lit windows tremble on the water.
 */
final class SeaLand extends Land {

    private static final float HORIZON = 600;
    /** The village hill's upper edge, x, y pairs from the water to the right edge. */
    private static final float[] HILL = {1220, 772, 1236, 724, 1300, 664, 1380, 612, 1460, 566, 1540, 524, 1640, 486,
            1760, 456, 1920, 436};
    private static final float[] BACK = {1110, 660, 1150, 618, 1200, 598, 1260, 562, 1340, 474, 1430, 422, 1520, 364, 1620, 334,
            1720, 302, 1820, 320, 1920, 292};
    private static final int[] PASTELS = {0xFFF1E4C8, 0xFFE8C27A, 0xFFE9B3A0, 0xFFE39A7E, 0xFFF4F1EA, 0xFFEDD98A,
            0xFFD98C64, 0xFFB9D3DC, 0xFFF0D0B0, 0xFFE7E1D2};

    private final Path coast0 = soft(HORIZON, 0, 452, 90, 430, 180, 452, 260, 418, 360, 458, 450, 468, 560, 500,
            660, 520, 760, 548, 860, 576, 980, HORIZON);
    private final Path coast1 = soft(HORIZON, 0, 500, 120, 484, 240, 506, 330, 490, 430, 520, 540, 548, 640, 572,
            720, 590, 790, HORIZON);
    private final Path coast2 = soft(HORIZON, 0, 560, 80, 548, 170, 566, 260, 580, 340, 592, 410, HORIZON);
    private final Path back = rightOf(BACK, 660);
    private final Path hill = rightOf(HILL, 772);
    private final Path sea = sea();

    /** Where the lit windows are, for their reflections on the water each frame. */
    private final List<float[]> lights = new ArrayList<>();

    SeaLand() {
        super(Kind.SEA);
        treeX = 1846;
        treeBase = 560;
        treeH = 118;
        candles = new float[][]{{1700, 600, 18}, {1736, 596, 24}, {1872, 566, 16}};
        eaveX0 = 1440;
        eaveX1 = 1640;
        eaveY = 586;
        skyline = new float[]{0, 452, 90, 430, 180, 452, 260, 418, 360, 458, 450, 468, 560, 500, 660, 520, 760, 548,
                860, 576, 980, 600, 1150, 600, 1260, 562, 1340, 474, 1430, 422, 1520, 364, 1620, 334, 1720, 302,
                1820, 320, 1920, 292};
    }

    /** A smooth ridge through the points, its foot along {@code base}: land seen across water. */
    private static Path soft(float base, float... xy) {
        Path p = new Path();
        p.moveTo(xy[0], base);
        p.lineTo(xy[0], xy[1]);
        for (int i = 2; i < xy.length - 2; i += 2) {
            float mx = (xy[i] + xy[i + 2]) / 2, my = (xy[i + 1] + xy[i + 3]) / 2;
            p.quadTo(xy[i], xy[i + 1], mx, my);
        }
        p.lineTo(xy[xy.length - 2], xy[xy.length - 1]);
        p.lineTo(xy[xy.length - 2], base);
        p.close();
        return p;
    }

    /** Land on the right: through the points, down to the water at {@code foot} and back along it. */
    private static Path rightOf(float[] xy, float foot) {
        Path p = new Path();
        p.moveTo(xy[0], foot);
        for (int i = 0; i < xy.length; i += 2) p.lineTo(xy[i], xy[i + 1]);
        p.lineTo(Scene.W, foot);
        p.close();
        return p;
    }

    private static Path sea() {
        Path p = new Path();
        p.addRect(0, HORIZON, Scene.W, Scene.H + 400, Path.Direction.CW);
        return p;
    }

    /** Where the village hill's surface is at x. */
    private static float hillAt(float x) {
        for (int i = 2; i < HILL.length; i += 2) {
            if (x <= HILL[i]) {
                float t = (x - HILL[i - 2]) / (HILL[i] - HILL[i - 2]);
                return HILL[i - 1] + (HILL[i + 1] - HILL[i - 1]) * t;
            }
        }
        return HILL[HILL.length - 1];
    }

    /** Where the light on the water comes from: the low sun, the high sun, or the moon. */
    private static float lightX(Scene s) {
        switch (s.phase) {
            case DAWN:
                return 1180;
            case DUSK:
                return 760;
            default:
                return 1500;
        }
    }

    @Override
    void draw(Scene s, Canvas c) {
        lights.clear();
        boolean spooky = s.season == Season.HALLOWEEN;
        Scene.Palette pal = s.pal;

        // ---- the far coast across the gulf, three ranges in the haze --------------------------------
        int coastLand = spooky ? 0xFF2A1C3A : s.lit(s.snowy() ? 0xFF8C98A0 : 0xFF5E7A62);
        Path[] coasts = {coast0, coast1, coast2};
        float[] hazes = {0.72f, 0.52f, 0.34f};
        for (int i = 0; i < coasts.length; i++) {
            int col = s.hazed(coastLand, hazes[i]);
            s.hill(c, coasts[i], col, 420 + i * 60, HORIZON);
            // Woods on the slopes, finer the farther they are.
            Random r = new Random(100 + i);
            s.dabs(c, r, coasts[i], new RectF(0, 410, 1000, HORIZON), 500 + i * 200,
                    new int[]{Scene.alpha(Scene.mix(col, 0xFF000000, 0.1f + i * 0.04f), 0.55f),
                            Scene.alpha(Scene.mix(col, 0xFFFFFFFF, 0.06f), 0.45f)}, 1.5f + i, 3.5f + i * 1.5f);
            s.grain(c, coasts[i], 0.3f);
        }
        if (s.glow() > 0) {
            // Villages along the far shore, their lights pricking the dusk.
            Random r = new Random(7);
            for (int i = 0; i < 46; i++) {
                float x = 40 + r.nextFloat() * 740, y = HORIZON - 2 - r.nextFloat() * r.nextFloat() * 60;
                s.paint.setColor(Scene.alpha(pal.win, (0.5f + r.nextFloat() * 0.5f) * s.glow()));
                c.drawCircle(x, y, 1.2f + r.nextFloat() * 0.9f, s.paint);
            }
        }

        // ---- the sea ----------------------------------------------------------------------------------
        int deep;
        switch (s.phase) {
            case DAY:
                deep = 0xFF1E5E8C;
                break;
            case DAWN:
                deep = 0xFF4A5282;
                break;
            case DUSK:
                deep = 0xFF46305C;
                break;
            default:
                deep = 0xFF091028;
        }
        if (spooky) deep = 0xFF140A26;
        s.shader(new LinearGradient(0, HORIZON, 0, 980, new int[]{Scene.mix(deep, pal.s3, 0.55f),
                Scene.mix(deep, pal.s3, 0.2f), deep, Scene.mix(deep, 0xFF000000, 0.3f)},
                new float[]{0f, 0.12f, 0.45f, 1f}, Shader.TileMode.CLAMP));
        c.drawPath(sea, s.paint);
        s.paint.setShader(null);
        boolean clear = s.sky != Season.Fx.RAIN && s.sky != Season.Fx.FOG && !spooky;
        float lx = lightX(s);
        if (clear) {
            int light = s.night() ? 0xFFE8E4D6 : s.day() ? 0xFFFFF6DA : 0xFFFFC890;
            float a = s.night() ? 0.22f : s.day() ? 0.32f : 0.55f;
            s.ellipseGlow(c, lx, HORIZON + 150, s.day() ? 150 : 95, 250, light, a);
        }
        // The swell: thousands of short strokes, finer and closer together towards the horizon.
        Random waves = new Random(21);
        int light = Scene.alpha(Scene.mix(deep, 0xFFFFFFFF, 0.35f), 0.35f);
        int dark = Scene.alpha(Scene.mix(deep, 0xFF000000, 0.35f), 0.35f);
        for (int i = 0; i < 1400; i++) {
            float d = waves.nextFloat();
            float y = HORIZON + 2 + d * d * 420, len = 6 + d * 60;
            float x = waves.nextFloat() * Scene.W;
            s.paint.setColor(waves.nextBoolean() ? light : dark);
            c.drawRect(x, y, x + len, y + 0.8f + d * 2.2f, s.paint);
        }

        // ---- the mountain behind the village, and the village hill -------------------------------
        int woods = spooky ? 0xFF1E1430 : s.lit(s.snowy() ? 0xFF8A9890 : 0xFF4E6A48);
        int backCol = s.hazed(woods, 0.38f);
        s.hill(c, back, backCol, 290, 640);
        Random br = new Random(31);
        s.dabs(c, br, back, new RectF(1100, 290, 1920, 660), 3200,
                new int[]{Scene.alpha(Scene.mix(backCol, 0xFF000000, 0.08f), 0.55f),
                        Scene.alpha(Scene.mix(backCol, 0xFFFFFFFF, 0.05f), 0.5f),
                        Scene.alpha(Scene.mix(backCol, 0xFF2A4030, 0.12f), 0.5f)}, 1.5f, 3.8f);
        // A few pale scars of bare limestone.
        s.dabs(c, br, back, new RectF(1300, 300, 1920, 520), 40,
                new int[]{Scene.alpha(s.hazed(s.lit(0xFFC8BCA4), 0.4f), 0.5f)}, 4, 10);
        s.grain(c, back, 0.3f);

        int scrub = spooky ? 0xFF241834 : s.lit(s.snowy() ? 0xFF9AA49A : 0xFF6E8452);
        s.hill(c, hill, scrub, 430, 760);
        Random hr = new Random(41);
        s.dabs(c, hr, hill, new RectF(1230, 430, 1920, 760), 2200,
                new int[]{Scene.alpha(Scene.mix(scrub, 0xFF000000, 0.2f), 0.75f), Scene.alpha(Scene.mix(scrub, 0xFFFFFFFF, 0.1f), 0.7f),
                        Scene.alpha(Scene.mix(scrub, 0xFF3A5A2A, 0.3f), 0.75f), Scene.alpha(Scene.mix(scrub, 0xFF8A7A50, 0.2f), 0.6f)}, 2.5f, 7);
        // Bare rock where the hill drops to the sea.
        Path cliff = new Path();
        cliff.moveTo(1236, 724);
        cliff.lineTo(1300, 664);
        cliff.lineTo(1340, 690);
        cliff.lineTo(1330, 760);
        cliff.lineTo(1236, 760);
        cliff.close();
        int rock = spooky ? 0xFF2C2238 : s.lit(0xFFB8A588);
        s.hill(c, cliff, rock, 664, 760);
        s.strokes(c, new Random(43), cliff, new RectF(1230, 660, 1345, 760), 70,
                new int[]{Scene.alpha(Scene.mix(rock, 0xFF000000, 0.3f), 0.6f), Scene.alpha(Scene.mix(rock, 0xFFFFFFFF, 0.2f), 0.5f)},
                14, 2, 0.2f);

        terraces(s, c);
        village(s, c);
        s.grain(c, hill, 0.25f);
        tower(s, c);
        guests(s, c, 1890, 540, 0.5f);

        // The hill's dark reflection in the water, fading out, and the surf along its foot.
        s.shader(new LinearGradient(0, 772, 0, 836, Scene.alpha(Scene.mix(scrub, 0xFF000000, 0.45f), 0.55f),
                Scene.alpha(scrub, 0f), Shader.TileMode.CLAMP));
        c.drawRect(1236, 772, Scene.W, 836, s.paint);
        s.paint.setShader(null);
        Path surf = new Path();
        surf.moveTo(1222, 772);
        for (float x = 1240; x <= Scene.W; x += 40) surf.quadTo(x - 20, 775, x, 772);
        s.stroke(c, surf, Scene.alpha(0xFFFFFFFF, s.night() ? 0.15f : 0.45f), 2.5f);

        // Foam along the foot of the hill.
        Path foam = new Path();
        foam.moveTo(1180, 728);
        foam.cubicTo(1210, 722, 1236, 730, 1262, 726);
        foam.cubicTo(1300, 734, 1330, 762, 1360, 764);
        s.stroke(c, foam, Scene.alpha(0xFFFFFFFF, s.night() ? 0.18f : 0.5f), 3);
    }

    /** Lemon terraces on the lower slope: dry-stone walls, dark leaves, a dusting of yellow. */
    private void terraces(Scene s, Canvas c) {
        if (s.season == Season.HALLOWEEN) return;
        Random r = new Random(51);
        int wall = s.lit(0xFFD8CCB4), leaf = s.lit(0xFF3E6A34), lemon = s.lit(0xFFF2D640);
        for (int k = 0; k < 6; k++) {
            float y = 600 + k * 22;
            float x0 = Math.max(1600, xAtHill(y) + 120);
            if (x0 >= 1910) continue;
            s.paint.setColor(wall);
            c.drawRect(x0, y, 1920, y + 2.5f, s.paint);
            RectF band = new RectF(x0, y - 12, 1920, y);
            s.dabs(c, r, null, band, (int) ((1920 - x0) / 5), new int[]{leaf, Scene.mix(leaf, 0xFF000000, 0.2f),
                    Scene.mix(leaf, 0xFFFFFFFF, 0.1f)}, 3, 7);
            if (!s.snowy()) s.dabs(c, r, null, band, (int) ((1920 - x0) / 14), new int[]{lemon}, 1.2f, 2f);
        }
    }

    /** Where the hill's surface reaches height y, going right from the water. */
    private static float xAtHill(float y) {
        for (int i = 2; i < HILL.length; i += 2) {
            if (HILL[i + 1] <= y) {
                float t = (y - HILL[i - 1]) / (HILL[i + 1] - HILL[i - 1]);
                return HILL[i - 2] + (HILL[i] - HILL[i - 2]) * t;
            }
        }
        return HILL[HILL.length - 2];
    }

    /**
     * The village: rows of pastel houses stepping up the hill, flat roofs, small windows, the church
     * and its bell tower among them. The higher rows first, so each row stands in front of the one above.
     */
    private void village(Scene s, Canvas c) {
        boolean spooky = s.season == Season.HALLOWEEN;
        Random r = new Random(61);
        for (int k = 9; k >= 0; k--) {
            float base = 704 - k * 24;
            float x = xAtHill(base) + 8;
            while (x < 1700) {
                float w = 18 + r.nextFloat() * 22, h = 16 + r.nextFloat() * 20;
                // Denser in the heart of the village, thinning towards its edges.
                float centre = 1 - Math.abs(x - 1480) / 300f;
                if (r.nextFloat() < 0.55f + 0.4f * centre) {
                    int wall = spooky ? Scene.mix(0xFF2E2440, PASTELS[r.nextInt(PASTELS.length)], 0.12f)
                            : s.lit(PASTELS[r.nextInt(PASTELS.length)]);
                    house(s, c, r, x, base, w, h, wall);
                }
                x += w + 2 + r.nextFloat() * 6;
            }
            if (k == 4) church(s, c, 1500, base);
        }
    }

    private void house(Scene s, Canvas c, Random r, float x, float base, float w, float h, int wall) {
        Paint p = s.paint;
        p.setColor(wall);
        c.drawRect(x, base - h, x + w, base + 6, p);
        p.setColor(Scene.mix(wall, 0xFF000000, 0.16f));
        c.drawRect(x + w - 3, base - h, x + w, base + 6, p);
        // The flat roof's parapet, and now and then a pergola on the terrace.
        p.setColor(Scene.mix(wall, 0xFF000000, 0.28f));
        c.drawRect(x - 1, base - h - 2, x + w + 1, base - h, p);
        if (r.nextFloat() < 0.18f) {
            p.setColor(s.lit(0xFF6E5A44));
            c.drawRect(x + 2, base - h - 8, x + 3.5f, base - h - 2, p);
            c.drawRect(x + w - 4, base - h - 8, x + w - 2.5f, base - h - 2, p);
            c.drawRect(x + 1, base - h - 9, x + w - 1, base - h - 7.5f, p);
            if (!s.snowy() && s.season != Season.HALLOWEEN) {
                s.dabs(c, r, null, new RectF(x, base - h - 12, x + w, base - h - 6), 6,
                        new int[]{s.lit(0xFFC2407A), s.lit(0xFF4E7A3A)}, 1.5f, 3f);
            }
        }
        int windows = 1 + (int) (w / 12);
        for (int i = 0; i < windows; i++) {
            float wx = x + (i + 1) * w / (windows + 1) - 2;
            float wy = base - h + 5 + r.nextFloat() * Math.max(0, h - 16);
            boolean lit = s.glow() > 0 && r.nextFloat() < 0.6f;
            if (lit) {
                p.setColor(s.pal.win);
                c.drawRect(wx, wy, wx + 4, wy + 6, p);
                s.glow(c, wx + 2, wy + 3, 3, s.pal.win, 0.45f * s.glow());
                lights.add(new float[]{wx + 2, wy + 3});
            } else {
                p.setColor(Scene.mix(wall, 0xFF2A3038, 0.7f));
                c.drawRect(wx, wy, wx + 4, wy + 6, p);
            }
        }
    }

    /** A church with a dome of yellow and green majolica, and its bell tower. */
    private void church(Scene s, Canvas c, float x, float base) {
        boolean spooky = s.season == Season.HALLOWEEN;
        int wall = spooky ? 0xFF3A3048 : s.lit(0xFFF4EDE0);
        Paint p = s.paint;
        p.setColor(wall);
        c.drawRect(x, base - 40, x + 52, base + 6, p);
        p.setColor(Scene.mix(wall, 0xFF000000, 0.15f));
        c.drawRect(x + 46, base - 40, x + 52, base + 6, p);
        c.drawRect(x + 10, base - 52, x + 42, base - 40, p);   // the drum
        // The dome, striped like majolica tiles.
        Path dome = new Path();
        dome.addArc(new RectF(x + 8, base - 76, x + 44, base - 30), 180, 180);
        dome.close();
        c.save();
        c.clipPath(dome);
        int yellow = spooky ? 0xFF4A3A20 : s.lit(0xFFE9C23A), green = spooky ? 0xFF1E2A20 : s.lit(0xFF2E7A56);
        for (int i = 0; i < 9; i++) {
            p.setColor(i % 2 == 0 ? yellow : green);
            float sx = x + 8 + i * 4;
            c.drawRect(sx, base - 76, sx + 4, base - 52, p);
        }
        s.shader(new LinearGradient(x + 8, 0, x + 44, 0, Scene.alpha(0xFFFFFFFF, 0.25f), Scene.alpha(0xFF000000, 0.3f),
                Shader.TileMode.CLAMP));
        c.drawRect(x + 8, base - 76, x + 44, base - 52, p);
        p.setShader(null);
        c.restore();
        p.setColor(wall);
        c.drawRect(x + 24.5f, base - 84, x + 27.5f, base - 75, p);
        c.drawRect(x + 22, base - 81, x + 30, base - 79, p);
        s.window(c, x + 22, base - 26, x + 30, base - 12);
        // The bell tower beside it.
        float t = x + 58;
        p.setColor(wall);
        c.drawRect(t, base - 74, t + 16, base + 6, p);
        p.setColor(Scene.mix(wall, 0xFF000000, 0.15f));
        c.drawRect(t + 12, base - 74, t + 16, base + 6, p);
        p.setColor(Scene.mix(wall, 0xFF000000, 0.55f));
        c.drawRect(t + 4, base - 66, t + 11, base - 56, p);
        c.drawCircle(t + 7.5f, base - 66, 3.5f, p);
        Path cap = new Path();
        cap.addArc(new RectF(t, base - 84, t + 16, base - 66), 180, 180);
        cap.close();
        s.fill(c, cap, green);
    }

    /** A round Saracen watchtower on a rock in the water. */
    private void tower(Scene s, Canvas c) {
        boolean spooky = s.season == Season.HALLOWEEN;
        int rock = spooky ? 0xFF2C2238 : s.lit(0xFF9A8A70), stone = spooky ? 0xFF3A3048 : s.lit(0xFFCDBB98);
        Path rocks = new Path();
        rocks.moveTo(1150, 716);
        rocks.cubicTo(1160, 694, 1178, 686, 1196, 684);
        rocks.cubicTo(1214, 682, 1226, 696, 1236, 716);
        rocks.close();
        s.hill(c, rocks, rock, 684, 716);
        s.strokes(c, new Random(71), rocks, new RectF(1150, 680, 1240, 716), 30,
                new int[]{Scene.alpha(Scene.mix(rock, 0xFF000000, 0.35f), 0.6f)}, 10, 1.5f, 0.3f);
        float x = 1176, b = 688, w = 30, h = 54;
        s.shader(new LinearGradient(x, 0, x + w, 0, new int[]{Scene.mix(stone, 0xFFFFFFFF, 0.1f), stone,
                Scene.mix(stone, 0xFF000000, 0.3f)}, null, Shader.TileMode.CLAMP));
        c.drawRect(x, b - h, x + w, b, s.paint);
        s.paint.setShader(null);
        s.paint.setColor(Scene.mix(stone, 0xFF000000, 0.12f));
        for (int i = 0; i < 5; i++) c.drawRect(x - 2 + i * 7, b - h - 6, x + 3 + i * 7, b - h, s.paint);
        c.drawRect(x - 2, b - h, x + w + 2, b - h + 3, s.paint);
        s.paint.setColor(Scene.mix(stone, 0xFF000000, 0.6f));
        c.drawRect(x + 12, b - h + 14, x + 17, b - h + 24, s.paint);
    }

    @Override
    void frame(Scene s, Canvas c, Paint fx, float t) {
        boolean clear = s.sky != Season.Fx.RAIN && s.sky != Season.Fx.FOG && s.season != Season.HALLOWEEN;
        glitter(s, c, fx, t, clear ? lightX(s) : -9999);
        sailboat(s, c, fx, t, -120, 1240, 640, 38, 300);
        motorboat(s, c, fx, t);
        if (s.glow() > 0) {
            // The village's lights, broken into trembling streaks on the water below it.
            for (int i = 0; i < lights.size(); i += 3) {
                float[] l = lights.get(i);
                float x = l[0] + 3 * (float) Math.sin(t * 0.8f + i);
                float len = 10 + 12 * (float) Math.abs(Math.sin(t * 0.9f + i * 1.3f));
                fx.setColor(Scene.alpha(s.pal.win, 0.16f + 0.12f * (float) Math.sin(t * 2 + i)));
                float y = 732 + (704 - l[1]) * 0.1f;
                c.drawRect(x, y, x + 2.5f, y + len, fx);
            }
        }
        if (s.phase != SceneView.Phase.NIGHT && clear) gulls(c, fx, t, s);
    }

    /** The sea catching the light: glints everywhere, crowded and bright in the path under the sun or moon. */
    private static void glitter(Scene s, Canvas c, Paint fx, float t, float lx) {
        for (int i = 0; i < 90; i++) {
            float d = (i * 0.61803f) % 1f;                       // 0 far, 1 near
            float y = HORIZON + 4 + d * d * 380;
            float x = (i * 211.7f + t * (4 + d * 8)) % (Scene.W + 100) - 50;
            float len = 4 + d * 30;
            float twinkle = 0.5f + 0.5f * (float) Math.sin(t * (1.5f + (i % 7) * 0.4f) + i * 2.1f);
            float a = (0.05f + 0.07f * d) * twinkle;
            fx.setColor(Scene.alpha(0xFFFFFAEB, a));
            c.drawRect(x, y, x + len, y + 1 + d * 1.5f, fx);
        }
        if (lx < -1000) return;
        float spread = s.day() ? 150 : 90;
        for (int i = 0; i < 70; i++) {
            float d = (i * 0.7548f) % 1f;
            float y = HORIZON + 3 + d * d * 330;
            float x = lx + (((i * 97.3f) % 2f) - 1f) * spread * (0.4f + d);
            float twinkle = Math.max(0, (float) Math.sin(t * (2.2f + (i % 5) * 0.7f) + i * 1.7f));
            fx.setColor(Scene.alpha(s.night() ? 0xFFF4F0E2 : 0xFFFFF3D0, 0.75f * twinkle));
            float len = 3 + d * 18;
            c.drawRect(x - len / 2, y, x + len / 2, y + 1.2f + d, fx);
        }
    }

    /** A little motorboat drawing a white wake across the bay. */
    private static void motorboat(Scene s, Canvas c, Paint fx, float t) {
        float period = 140, u = (t % period) / period;
        float x = 1120 - 1260 * u, y = 676;
        int hull = s.lit(0xFFF4F1EA);
        fx.setColor(Scene.alpha(0xFFFFFFFF, s.night() ? 0.12f : 0.4f));
        for (int i = 0; i < 6; i++) {
            float wx = x + 14 + i * 16, spread = 1 + i * 1.6f;
            c.drawRect(wx, y + 3 - spread * 0.3f, wx + 12, y + 3 + spread * 0.3f + 0.8f, fx);
        }
        fx.setColor(hull);
        Path p = new Path();
        p.moveTo(x - 12, y);
        p.lineTo(x + 14, y);
        p.lineTo(x + 12, y + 5);
        p.lineTo(x - 8, y + 5);
        p.close();
        c.drawPath(p, fx);
        fx.setColor(s.lit(0xFF3A5A7A));
        c.drawRect(x - 2, y - 5, x + 6, y, fx);
        if (s.glow() > 0) {
            fx.setColor(Scene.alpha(s.pal.win, 0.9f));
            c.drawCircle(x + 2, y - 6, 1.6f, fx);
        }
    }

    /** Three gulls gliding high over the bay, now and then a slow wingbeat. */
    private static void gulls(Canvas c, Paint fx, float t, Scene s) {
        fx.setStyle(Paint.Style.STROKE);
        fx.setStrokeCap(Paint.Cap.ROUND);
        fx.setStrokeWidth(2.2f);
        fx.setColor(Scene.alpha(s.day() ? 0xFF3A4048 : 0xFF2A2030, 0.75f));
        for (int i = 0; i < 3; i++) {
            float period = 70 + i * 17;
            float u = ((t + i * 23) % period) / period;
            float x = -60 + (Scene.W + 120) * u, y = 300 + i * 46 + 18 * (float) Math.sin(t * 0.3f + i);
            float beat = (float) Math.sin(t * 2.2f + i) > 0.85f ? (float) Math.sin(t * 9 + i) : 0.3f;
            float span = 13 - i * 2, lift = span * 0.45f * beat;
            Path p = new Path();
            p.moveTo(x - span, y - lift);
            p.quadTo(x - span * 0.5f, y - lift - 4, x, y);
            p.quadTo(x + span * 0.5f, y - lift - 4, x + span, y - lift);
            c.drawPath(p, fx);
        }
        fx.setStyle(Paint.Style.FILL);
    }
}
