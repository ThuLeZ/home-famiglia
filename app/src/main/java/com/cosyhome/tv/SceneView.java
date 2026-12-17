package com.cosyhome.tv;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

import java.util.Random;

/**
 * The landscape behind the clock: a sky that follows the sun, the seasons and the weather, over the
 * land around the TV ({@link Land}: hills, mountains, sea, plain or lake).
 *
 * Drawn on a 1920x1080 design canvas and scaled to the view. Everything that never moves is painted
 * once per phase into {@link #still}; each frame only adds the stars, clouds, smoke, water and weather
 * on top, at about 25 fps, so the TV's GPU is mostly drawing one bitmap.
 */
public class SceneView extends View {

    enum Phase { DAWN, DAY, DUSK, NIGHT }

    interface Listener {
        /** A new still image (and blurred copy) is ready: the phase or the size changed. */
        void onSceneChanged();
    }

    private static final float W = Scene.W, H = Scene.H;
    private static final long FRAME_MS = 40;

    private static final Scene.Palette DAWN = new Scene.Palette(0xFF323F6E, 0xFFB88AA6, 0xFFF2CBA8,
            0xFF9384A6, 0xFF655A88, 0xFF3C355C, 0xFFFFCB8C, 0.5f, false);
    private static final Scene.Palette DAY = new Scene.Palette(0xFF5B9DCB, 0xFFA3CCE6, 0xFFE6F1F2,
            0xFFA9C98E, 0xFF7FAE73, 0xFF4F8257, 0xFF3A4048, 0f, true);
    private static final Scene.Palette DUSK = new Scene.Palette(0xFF2B2650, 0xFFA45B7A, 0xFFF1AA6C,
            0xFF8C5769, 0xFF5B3456, 0xFF2D1D37, 0xFFFFBE6E, 0.75f, false);
    private static final Scene.Palette NIGHT = new Scene.Palette(0xFF060914, 0xFF0F1835, 0xFF202D55,
            0xFF1F2946, 0xFF161D35, 0xFF0D1224, 0xFFFFBE6E, 1f, false);

    /** Land colours of each season by daylight, far to near. */
    private static final int[][] SEASON_HILLS = {
            /* CHRISTMAS */ {0xFFF0F5F9, 0xFFDCE6EE, 0xFFC3D2DE},
            /* HALLOWEEN */ {0xFF3A1E46, 0xFF261433, 0xFF120A1C},
            /* SPRING    */ {0xFFB3D08F, 0xFF86B46F, 0xFF55875A},
            /* SUMMER    */ {0xFFD6C983, 0xFFADAE62, 0xFF718B47},
            /* AUTUMN    */ {0xFFD9B072, 0xFFB57E47, 0xFF7B4F31},
            /* WINTER    */ {0xFFBAC7CA, 0xFF93A4A9, 0xFF677980},
            /* EASTER    */ {0xFFB8D592, 0xFF8ABA72, 0xFF5A8C5C},
    };

    /** Stars as {x, y, radius, bright}: fixed, so the sky looks the same every night. */
    private static final float[][] STARS = new float[70][];
    /** Cloud drift lanes as {start x, y, sprite, speed px/s}. */
    private static final float[][] CLOUDS = {
            {200, 150, 0, 6}, {900, 240, 1, 4.5f}, {1500, 110, 2, 5.5f}, {1250, 290, 1, 3.5f}, {-200, 210, 2, 4}};

    static {
        Random r = new Random(7);
        for (int i = 0; i < STARS.length; i++) {
            float y = (float) Math.pow(r.nextFloat(), 1.4) * 560;   // denser high up, thinning at the horizon
            STARS[i] = new float[]{r.nextFloat() * W, y, 0.9f + r.nextFloat() * 1.5f, r.nextFloat() < 0.12f ? 1 : 0};
        }
    }

    private final Scene scene = new Scene();
    /** The photo for this land and moment, when there is one; else the land is drawn. */
    private Backdrop backdrop;
    /** How far the photo sits above its place, to lift the village clear of the rows. */
    private float photoShift;
    private Land land = Land.of(Land.Kind.HILLS);
    /** The Home's plain seasonal background instead of the landscape: see {@link SeasonBackground}. */
    private boolean plain;
    private Bitmap still;
    private Bitmap blurred;
    /** Soft cloud shapes, drawn once per still and moved each frame. Null when the sky has none. */
    private Bitmap[] clouds;
    private Listener listener;
    private boolean running;
    private final long start = SystemClock.uptimeMillis();
    /** For the per-frame touches, whose colours carry their own fades. */
    private final Paint fx = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint rain = new Paint(Paint.ANTI_ALIAS_FLAG);

    public SceneView(Context context, AttributeSet attrs) {
        super(context, attrs);
        scene.pal = NIGHT;
    }

    void setListener(Listener l) {
        listener = l;
    }

    Phase phase() {
        return scene.phase;
    }

    Land.Kind land() {
        return land.kind;
    }

    /** No landscape: the season's own background, with its effects and the weather over it. */
    void setPlain(boolean on) {
        if (on == plain) return;
        plain = on;
        if (still != null) rebuild();
    }

    /** Daytime has a light sky, so the clock switches to dark text; rain dims it again. */
    boolean wantsDarkText() {
        if (plain) return false;
        if (backdrop != null) return backdrop.lightCorner && scene.sky != Season.Fx.RAIN;
        return scene.pal.darkText && scene.sky != Season.Fx.RAIN;
    }

    /** A small, heavily blurred copy of the still scene, for the glass panels to sample. */
    Bitmap blurred() {
        return blurred;
    }

    /** Halloween is always after dark. Redraws the still only when something in it changed. */
    void update(Phase p, Season s, Season.Fx f) {
        if (s == Season.HALLOWEEN && p != Phase.DUSK) p = Phase.NIGHT;
        if (p == scene.phase && s == scene.season && f == scene.sky && still != null) return;
        scene.phase = p;
        scene.season = s;
        scene.sky = f;
        scene.pal = palette(p, s);
        rebuild();
    }

    /** The land around the TV; redraws only when it changes. */
    void setLand(Land.Kind kind) {
        if (kind == land.kind) return;
        land = Land.of(kind);
        if (still != null) rebuild();
    }

    void setLift(float designPixels) {
        if (plain) designPixels = 0;   // nothing to lift clear of the rows
        if (designPixels == scene.lift) return;
        scene.lift = designPixels;
        if (still != null) rebuild();
    }

    private static Scene.Palette palette(Phase p, Season s) {
        Scene.Palette b = p == Phase.DAWN ? DAWN : p == Phase.DAY ? DAY : p == Phase.DUSK ? DUSK : NIGHT;
        int[] h = SEASON_HILLS[s.ordinal()];
        switch (s) {
            case HALLOWEEN:
                return p == Phase.DUSK
                        ? new Scene.Palette(0xFF1C0E3A, 0xFF6A2358, 0xFFE8722A, 0xFF4A2650, 0xFF2E1838, 0xFF160C20, 0xFFFFB347, 1f, false)
                        : new Scene.Palette(0xFF0C0720, 0xFF27104A, 0xFF6E2C40, 0xFF2C173E, 0xFF1C0F2C, 0xFF0E0718, 0xFFFFB347, 1f, false);
            case CHRISTMAS:
                if (p == Phase.DAY) return b.hills(h[0], h[1], h[2]);
                if (p == Phase.NIGHT) return b.hills(0xFF4A5880, 0xFF38446A, 0xFF283253);
                return b.hills(0xFFCFC8DC, 0xFFAAA2C2, 0xFF7E789C);
            default:
                if (p == Phase.NIGHT) return b;
                if (p == Phase.DAY) return b.hills(h[0], h[1], h[2]);
                // Dawn and dusk tint the season's colours with their own light.
                return b.hills(Scene.mix(h[0], b.h1, 0.55f), Scene.mix(h[1], b.h2, 0.55f), Scene.mix(h[2], b.h3, 0.55f));
        }
    }

    /** Frees the full-screen still while an app is in front; the next {@link #update} redraws it. */
    void release() {
        still = null;
        backdrop = null;
        clouds = null;
    }

    /** Animate only while Home is on screen. */
    void setRunning(boolean run) {
        running = run;
        if (run) invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        rebuild();
    }

    private void rebuild() {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        // Full colour (about 8 MB at 1080p): RGB_565 bands visibly in the dark sky and the moon's glow.
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        c.scale(w / W, h / H);
        backdrop = plain ? null
                : Backdrop.load(getResources(), getContext().getPackageName(), land.kind, scene.phase, scene.season, w);
        if (plain) {
            SeasonBackground.draw(c, scene.season, scene.phase, scene.sky);
            if (scene.sky == Season.Fx.FOG) drawFog(c);
        } else if (backdrop != null) {
            drawPhoto(c);
            backdrop.photo = null;
        } else {
            drawStill(c);
        }
        still = bmp;
        clouds = plain || backdrop != null || scene.night() || scene.sky == Season.Fx.RAIN ? null : cloudSprites(w / W);
        blurred = Blur.of(bmp, 8, 5);
        invalidate();
        if (listener != null) listener.onSceneChanged();
    }

    // ---- the photo ------------------------------------------------------------------------------------

    /**
     * The photo full screen, lifted like the drawn land so its village clears the rows; the strip of
     * sea at its foot stretched into the gap left at the bottom. Then the weather over it.
     */
    private void drawPhoto(Canvas c) {
        Bitmap photo = backdrop.photo;
        photoShift = Math.min(scene.lift, 140);
        android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG);
        c.drawBitmap(photo, null, new android.graphics.RectF(0, -photoShift, W, H - photoShift), p);
        if (photoShift > 0) {
            int strip = Math.max(1, photo.getHeight() / 14);
            android.graphics.Rect src = new android.graphics.Rect(0, photo.getHeight() - strip, photo.getWidth(), photo.getHeight());
            c.drawBitmap(photo, src, new android.graphics.RectF(0, H - photoShift - 1, W, H), p);
        }
        Scene s = scene;
        if (s.sky == Season.Fx.FOG) {
            c.save();
            c.translate(0, -s.lift);
            drawFog(c);
            c.restore();
        }
        if (s.sky == Season.Fx.RAIN) {
            // Overcast: the picture dims, with a soft bank of cloud along the top.
            s.paint.setColor(0x661E2834);
            c.drawRect(0, 0, W, H, s.paint);
            s.paint.setMaskFilter(new BlurMaskFilter(40, BlurMaskFilter.Blur.NORMAL));
            s.paint.setColor(0xB04C5562);
            c.drawOval(-200, -160, 900, 200, s.paint);
            c.drawOval(600, -180, 1500, 170, s.paint);
            c.drawOval(1200, -150, 2150, 210, s.paint);
            s.paint.setMaskFilter(null);
        }
    }

    /** What moves over the photo: glints on the water, lights and stars that twinkle, reflections. */
    private void photoFrame(Canvas c, float t) {
        Backdrop b = backdrop;
        Scene s = scene;
        c.save();
        c.translate(0, -photoShift);
        boolean clear = s.sky != Season.Fx.RAIN && s.sky != Season.Fx.FOG;
        // Glints across the water, crowded under the sun or the moon.
        for (int i = 0; i < 110; i++) {
            float d = (i * 0.61803f) % 1f;
            float y = b.horizon + 6 + d * d * 420;
            float x = (i * 211.7f + t * (3 + d * 6)) % (W + 100) - 50;
            if (!b.water(x, y)) continue;
            float tw = 0.5f + 0.5f * (float) Math.sin(t * (1.3f + (i % 7) * 0.4f) + i * 2.1f);
            fx.setColor(Scene.alpha(0xFFFFFAEB, (s.night() ? 0.04f : 0.07f + 0.06f * d) * tw));
            c.drawRect(x, y, x + 4 + d * 26, y + 1 + d * 1.4f, fx);
        }
        if (clear) {
            float spread = s.day() ? 220 : 70;
            int glint = s.night() ? 0xFFF4F0E2 : s.day() ? 0xFFFFFFFF : 0xFFFFE0B0;
            for (int i = 0; i < 80; i++) {
                float d = (i * 0.7548f) % 1f;
                float y = b.horizon + 4 + d * d * 380;
                float x = b.lightX + (((i * 97.3f) % 2f) - 1f) * spread * (0.3f + d);
                if (!b.water(x, y)) continue;
                float tw = Math.max(0, (float) Math.sin(t * (2.0f + (i % 5) * 0.7f) + i * 1.7f));
                fx.setColor(Scene.alpha(glint, (s.night() ? 0.45f : 0.7f) * tw));
                float len = 3 + d * 16;
                c.drawRect(x - len / 2, y, x + len / 2, y + 1.2f + d, fx);
            }
        }
        if (s.phase != Phase.DAY) {
            boolean festive = s.season == Season.CHRISTMAS;
            for (int i = 0; i < b.lights.size(); i++) {
                float[] l = b.lights.get(i);
                // Most lights steady, some flickering softly; at Christmas they all sparkle.
                if (!festive && i % 3 != 0) continue;
                float speed = festive ? 1.6f + (i % 7) * 0.5f : 0.6f + (i % 5) * 0.3f;
                float on = Math.max(0, (float) Math.sin(t * speed + i * 1.9f));
                fx.setColor(Scene.alpha((int) l[3], (festive ? 0.28f : 0.2f) * on));
                c.drawCircle(l[0], l[1], l[2] * 1.3f, fx);
                // Its reflection trembling on the water below.
                if (i % 4 == 0 && b.water(l[0], b.shoreY + 20)) {
                    // Short, wavering slivers of light in a loose column, as the water breaks it up.
                    for (int k = 0; k < 3; k++) {
                        float y = b.shoreY + 16 + ((i * 37 + k * 53) % 160);
                        float x = l[0] + 4 * (float) Math.sin(t * 0.7f + i + k * 2.1f);
                        float a = 0.05f + 0.07f * (0.5f + 0.5f * (float) Math.sin(t * 1.7f + i + k));
                        float len = 4 + 6 * (float) Math.abs(Math.sin(t * 0.9f + i * 1.3f + k));
                        fx.setColor(Scene.alpha((int) l[3], a));
                        c.drawRect(x - len / 2, y, x + len / 2, y + 1.5f, fx);
                    }
                }
            }
            for (int i = 0; i < b.stars.size(); i++) {
                float[] st = b.stars.get(i);
                float tw = 0.5f + 0.5f * (float) Math.sin(t * (0.7f + (i % 7) * 0.2f) + i);
                fx.setColor(Scene.alpha(0xFFFFFAF0, 0.55f * tw));
                c.drawCircle(st[0], st[1], 1.6f, fx);
            }
        }
        garlands(c, t, b);
        c.restore();
        // Christmas: a few slow flakes drifting down, whatever the weather says, unless it already snows.
        if (s.season == Season.CHRISTMAS && s.sky != Season.Fx.SNOW && s.sky != Season.Fx.RAIN) festiveSnow(c, t);
    }

    /** Strings of warm bulbs hanging between the houses, each bulb breathing on its own beat. */
    private void garlands(Canvas c, float t, Backdrop b) {
        float glow = scene.day() ? 0.55f : 1f;
        int n = 0;
        for (float[] g : b.garlands) {
            float len = (float) Math.hypot(g[2] - g[0], g[3] - g[1]);
            int bulbs = Math.max(3, (int) (len / 9));
            float sag = Math.min(10, len * 0.06f);
            // The wire, faint.
            android.graphics.Path wire = new android.graphics.Path();
            wire.moveTo(g[0], g[1]);
            wire.quadTo((g[0] + g[2]) / 2, (g[1] + g[3]) / 2 + sag * 2, g[2], g[3]);
            fx.setStyle(Paint.Style.STROKE);
            fx.setStrokeWidth(1f);
            fx.setColor(Scene.alpha(0xFF3A3020, 0.35f));
            c.drawPath(wire, fx);
            fx.setStyle(Paint.Style.FILL);
            for (int k = 0; k <= bulbs; k++, n++) {
                float u = k / (float) bulbs;
                float x = g[0] + (g[2] - g[0]) * u, y = g[1] + (g[3] - g[1]) * u + sag * 4 * u * (1 - u);
                float on = 0.55f + 0.45f * (float) Math.sin(t * (1.2f + (n % 5) * 0.31f) + n * 1.7f);
                int color = n % 4 == 0 ? 0xFFFFF1C4 : n % 7 == 0 ? 0xFFFF8A6A : 0xFFFFD27A;
                fx.setColor(Scene.alpha(color, 0.32f * on * glow));
                c.drawCircle(x, y, 6.5f, fx);
                fx.setColor(Scene.alpha(color, 0.75f + 0.25f * on));
                c.drawCircle(x, y, 2.4f, fx);
            }
        }
    }

    private void festiveSnow(Canvas c, float s) {
        for (int i = 0; i < 70; i++) {
            float depth = (i % 4) / 3f;
            float r = 1.2f + depth * 2.4f;
            float y = (i * 151 + s * (18 + depth * 30)) % (H + 20) - 10;
            float x = ((i * 271) % W) + (16 + depth * 18) * (float) Math.sin(s * (0.35f + depth * 0.3f) + i);
            fx.setColor(Color.argb(Math.round(90 + depth * 110), 255, 255, 255));
            c.drawCircle(x, y, r, fx);
        }
    }

    // ---- the still layers -------------------------------------------------------------------------

    private void drawStill(Canvas c) {
        Scene s = scene;
        Scene.Palette pal = s.pal;
        Paint paint = s.paint;
        float lift = s.lift;
        // Sky: deep at the top, light at the horizon.
        s.shader(new LinearGradient(0, 0, 0, 700 - lift, new int[]{pal.s1, pal.s2, pal.s3},
                new float[]{0f, 0.62f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, W, H, paint);
        paint.setShader(null);

        boolean overcast = s.sky == Season.Fx.RAIN && s.season != Season.HALLOWEEN;
        c.save();
        c.translate(0, -lift);
        // The low sun warms a wide stretch of sky along the horizon.
        if (!overcast && (s.phase == Phase.DAWN || s.phase == Phase.DUSK)) {
            float x = s.phase == Phase.DAWN ? 1180 : 760;
            s.ellipseGlow(c, x, land.lowSunY(x) + 8, 820, 260, s.phase == Phase.DAWN ? 0xFFFFD9B0 : 0xFFFFB878, 0.55f);
        }
        if (!overcast) drawSunOrMoon(c);
        c.restore();

        if (s.season == Season.HALLOWEEN) {
            // A big low moon, with a soft halo and a couple of craters.
            s.glowDisc(c, 1420, 280, 140, 0xFFF4C766, 0xFFF0A040, 0.32f);
            s.fill(c, Scene.circle(1365, 232, 22), 0x33B87A2A);
            s.fill(c, Scene.circle(1462, 322, 32), 0x2EB87A2A);
            s.fill(c, Scene.circle(1480, 214, 13), 0x2EB87A2A);
        }

        c.save();
        c.translate(0, -lift);
        land.draw(s, c);
        if (s.sky == Season.Fx.FOG || land.seasonalFog(s)) drawFog(c);
        c.restore();

        if (overcast) {
            // Overcast: the whole picture dims, with a heavy, soft cloud bank along the top.
            paint.setColor(0x5E1E2834);
            c.drawRect(0, 0, W, H, paint);
            paint.setMaskFilter(new BlurMaskFilter(40, BlurMaskFilter.Blur.NORMAL));
            paint.setColor(0xD04C5562);
            c.drawOval(-200, -160, 900, 200, paint);
            c.drawOval(600, -180, 1500, 170, paint);
            c.drawOval(1200, -150, 2150, 210, paint);
            paint.setColor(0xB05A6370);
            c.drawOval(300, 60, 1100, 260, paint);
            c.drawOval(1100, 40, 1900, 250, paint);
            paint.setMaskFilter(null);
        }
    }

    private void drawSunOrMoon(Canvas c) {
        Scene s = scene;
        float lift = s.lift;
        switch (s.phase) {
            case DAWN:
                s.glowDisc(c, 1180, land.lowSunY(1180), 60, 0xFFFFE6C4, 0xFFFFD39C, 0.5f);
                break;
            case DAY:
                s.glowDisc(c, 1500, 210 + lift, 54, 0xFFFFFBEC, 0xFFFFF4D2, 0.5f);
                break;
            case DUSK:
                s.glowDisc(c, 760, land.lowSunY(760), 70, 0xFFFFD29A, 0xFFFFB46B, 0.55f);
                break;
            case NIGHT:
                if (s.season == Season.HALLOWEEN) break;
                s.glow(c, 1500, 210 + lift, 46, 0xFFE8E4D6, 0.18f);
                // The crescent: the moon's disc less an offset shadow disc, so the unlit part never
                // reaches past the moon's edge.
                Path moon = Scene.circle(1500, 210 + lift, 46);
                moon.op(Scene.circle(1520, 197 + lift, 41), Path.Op.DIFFERENCE);
                s.shader(new LinearGradient(1454, 0, 1546, 0, 0xFFF6F0DE, 0xFFD8D0BC, Shader.TileMode.CLAMP));
                c.drawPath(moon, s.paint);
                s.paint.setShader(null);
                break;
        }
    }

    /** Banks of fog lying over the land, thickest low down, the far land lost in them. */
    private void drawFog(Canvas c) {
        Scene s = scene;
        int fog = Scene.mix(s.pal.s3, 0xFFFFFFFF, s.night() ? 0.05f : 0.35f);
        if (s.night()) fog = Scene.mix(fog, 0xFF8090B0, 0.3f);
        s.shader(new LinearGradient(0, 470, 0, 760, new int[]{Scene.alpha(fog, 0f), Scene.alpha(fog, 0.62f),
                Scene.alpha(fog, 0.4f)}, new float[]{0f, 0.6f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 470, W, H + 400, s.paint);
        s.paint.setShader(null);
        s.paint.setMaskFilter(new BlurMaskFilter(30, BlurMaskFilter.Blur.NORMAL));
        s.paint.setColor(Scene.alpha(fog, 0.5f));
        c.drawOval(-200, 600, 900, 680, s.paint);
        c.drawOval(700, 620, 1700, 700, s.paint);
        c.drawOval(1300, 590, 2200, 660, s.paint);
        s.paint.setMaskFilter(null);
    }

    // ---- clouds -----------------------------------------------------------------------------------

    /**
     * Three cumulus clouds at screen resolution: many overlapping puffs on a flat base, softened, lit
     * from above and shaded beneath, coloured by the light of the phase; at dawn and dusk their
     * undersides glow with the low sun.
     */
    private Bitmap[] cloudSprites(float scale) {
        Phase phase = scene.phase;
        int top, bottom, rim;
        switch (phase) {
            case DAY:
                top = 0xFFFFFFFF;
                bottom = 0xFFC9D6E2;
                rim = 0xFFFFFFFF;
                break;
            case DAWN:
                top = 0xFFFFEDE4;
                bottom = 0xFF9E8AA6;
                rim = 0xFFFFD2B0;
                break;
            default:
                top = 0xFFFFDCC8;
                bottom = 0xFF8E6A8A;
                rim = 0xFFFFB27A;
        }
        Bitmap[] out = new Bitmap[3];
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Random r = new Random(5);
        for (int i = 0; i < out.length; i++) {
            int w = Math.round(500 * scale), h = Math.round(200 * scale);
            Bitmap b = Bitmap.createBitmap(Math.max(1, w), Math.max(1, h), Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            c.scale(scale, scale);
            float width = 260 + i * 50, left = (500 - width) / 2, base = 150;
            // The body: puffs scattered along an uneven dome, bigger towards the middle, on a flat base.
            Path body = new Path(), light = new Path();
            int puffs = 9 + i * 3;
            for (int k = 0; k < puffs; k++) {
                float t = (k + 0.5f) / puffs;
                float cx = left + width * t + (r.nextFloat() - 0.5f) * 30;
                float dome = (float) Math.sin(Math.PI * t);
                float rad = 20 + 44 * dome * (0.6f + r.nextFloat() * 0.6f);
                float cy = base - rad * 0.5f - 30 * dome - r.nextFloat() * 14;
                body.addCircle(cx, cy, rad, Path.Direction.CW);
                light.addCircle(cx - rad * 0.15f, cy - rad * 0.2f, rad * 0.72f, Path.Direction.CW);
            }
            body.addRect(left + 14, base - 30, left + width - 14, base, Path.Direction.CW);
            Path below = new Path();
            below.addRect(0, base, 500, 200, Path.Direction.CW);
            body.op(below, Path.Op.DIFFERENCE);
            int under = phase == Phase.DAY ? bottom : Scene.mix(bottom, rim, 0.45f);
            p.setMaskFilter(new BlurMaskFilter(10 * scale, BlurMaskFilter.Blur.NORMAL));
            p.setShader(new LinearGradient(0, 20, 0, base, new int[]{top, Scene.mix(top, bottom, 0.4f), under},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            c.drawPath(body, p);
            // Sunlight on the upper side of the puffs, soft enough to read as volume, not as shapes.
            p.setShader(null);
            p.setMaskFilter(new BlurMaskFilter(16 * scale, BlurMaskFilter.Blur.NORMAL));
            p.setColor(Scene.alpha(top, 0.45f));
            light.op(below, Path.Op.DIFFERENCE);
            c.drawPath(light, p);
            out[i] = b;
        }
        return out;
    }

    // ---- each frame -------------------------------------------------------------------------------

    @Override
    protected void onDraw(Canvas canvas) {
        if (still == null) return;
        canvas.drawBitmap(still, 0, 0, null);
        Scene s = scene;
        float seconds = (SystemClock.uptimeMillis() - start) / 1000f;
        float sx = getWidth() / W;
        canvas.save();
        canvas.scale(sx, getHeight() / H);
        boolean overcast = s.sky == Season.Fx.RAIN;
        if (plain) {
            plainFrame(canvas, seconds);
            canvas.restore();
            if (running) postInvalidateDelayed(FRAME_MS);
            return;
        }
        if (backdrop != null) {
            photoFrame(canvas, seconds);
            if (s.season == Season.EASTER && s.sky != Season.Fx.RAIN) drawPetals(canvas, seconds);
            if (s.sky == Season.Fx.RAIN) drawRain(canvas, seconds);
            else if (s.sky == Season.Fx.SNOW) drawSnow(canvas, seconds);
            canvas.restore();
            if (running) postInvalidateDelayed(FRAME_MS);
            return;
        }
        if (!overcast && (s.night() || s.phase == Phase.DUSK)) drawStars(canvas, seconds, s.night() ? 1f : 0.3f);
        if (clouds != null) drawClouds(canvas, seconds, sx);
        canvas.save();
        canvas.translate(0, -s.lift);
        land.frame(s, canvas, fx, seconds);
        if (s.phase != Phase.DAY && land.smokeX >= 0) drawSmoke(canvas, seconds);
        if (s.season == Season.CHRISTMAS) drawLights(canvas, seconds);
        if (s.season == Season.HALLOWEEN) drawCandles(canvas, seconds);
        canvas.restore();
        if (s.season == Season.HALLOWEEN) drawBats(canvas, seconds);
        if (s.season == Season.EASTER && s.sky != Season.Fx.RAIN) drawPetals(canvas, seconds);
        if (s.sky == Season.Fx.RAIN) drawRain(canvas, seconds);
        else if (s.sky == Season.Fx.SNOW) drawSnow(canvas, seconds);
        canvas.restore();
        if (running) postInvalidateDelayed(FRAME_MS);
    }

    /**
     * What moves over the plain background: the season's own touch, then the weather. Rain and snow
     * take the place of anything else falling; the bats and the sparkles stay.
     */
    private void plainFrame(Canvas c, float t) {
        Scene s = scene;
        boolean falling = s.sky == Season.Fx.RAIN || s.sky == Season.Fx.SNOW;
        switch (s.season) {
            case CHRISTMAS:
                drawSparkles(c, t);
                if (!falling) drawLightSnow(c, t, 45);
                break;
            case WINTER:
                if (!falling) drawLightSnow(c, t, 60);
                break;
            case SPRING:
            case EASTER:
                if (!falling) drawPetals(c, t);
                break;
            case SUMMER:
                if (s.sky != Season.Fx.RAIN) drawFireflies(c, t, s.night() || s.phase == Phase.DUSK);
                break;
            case AUTUMN:
                if (!falling) drawLeaves(c, t);
                break;
            case HALLOWEEN:
                drawBats(c, t);
                break;
        }
        if (s.sky == Season.Fx.RAIN) drawRain(c, t);
        else if (s.sky == Season.Fx.SNOW) drawSnow(c, t);
    }

    /** Christmas: small four-pointed glints that come and go among the lights. */
    private void drawSparkles(Canvas c, float s) {
        for (int i = 0; i < 26; i++) {
            float x = 560 + (i * 397) % 1360, y = 30 + (i * 211) % 620;
            float on = (float) Math.max(0, Math.sin(s * (0.5f + (i % 5) * 0.11f) + i * 1.9f));
            if (on < 0.05f) continue;
            float r = 5 + (i % 3) * 3;
            fx.setColor(Scene.alpha(i % 3 == 0 ? 0xFFFFE6A8 : 0xFFFFF6E6, 0.6f * on));
            fx.setStrokeWidth(1.6f);
            c.drawLine(x - r * on, y, x + r * on, y, fx);
            c.drawLine(x, y - r * on, x, y + r * on, fx);
            fx.setColor(Scene.alpha(0xFFFFF0D0, 0.18f * on));
            c.drawCircle(x, y, r * 0.9f, fx);
        }
    }

    /** A few slow flakes, for the season rather than the weather. */
    private void drawLightSnow(Canvas c, float s, int n) {
        for (int i = 0; i < n; i++) {
            float depth = (i % 3) / 2f;
            float r = 1.4f + depth * 2.4f;
            float speed = 18 + depth * 26;
            float y = (i * 131 + s * speed) % (H + 20) - 10;
            float x = ((i * 277) % W) + (16 + depth * 18) * (float) Math.sin(s * (0.3f + depth * 0.3f) + i);
            fx.setColor(Color.argb(Math.round(80 + depth * 110), 255, 255, 255));
            c.drawCircle(x, y, r, fx);
        }
    }

    /** Autumn: leaves in amber, rust and ochre drifting down and turning. */
    private void drawLeaves(Canvas c, float s) {
        int[] colors = {0xFFD9893A, 0xFFB8502A, 0xFFE0B04A, 0xFF9C3E22};
        for (int i = 0; i < 22; i++) {
            float depth = (i % 3) / 2f;
            float size = 12 + depth * 12;
            float period = 26 - depth * 9;
            float u = ((s + i * 4.3f) % period) / period;
            float y = -30 + (H + 60) * u;
            float x = ((i * 251 + s * (10 + depth * 8)) % (W + 200)) - 100 + 60 * (float) Math.sin(s * 0.5f + i);
            float turn = 40 * (float) Math.sin(s * (0.8f + (i % 4) * 0.2f) + i) + i * 37;
            c.save();
            c.translate(x, y);
            c.rotate(turn);
            fx.setColor(Scene.alpha(colors[i % colors.length], 0.5f + 0.35f * depth));
            c.drawPath(SeasonBackground.leaf(size), fx);
            c.restore();
        }
    }

    /** Summer: fireflies at dusk and night, specks of light floating by day. */
    private void drawFireflies(Canvas c, float s, boolean dark) {
        for (int i = 0; i < 28; i++) {
            float x = (i * 337 + 40 * (float) Math.sin(s * 0.23f + i * 1.3f) + s * (4 + i % 4)) % W;
            float y = 120 + (i * 173) % 780 + 30 * (float) Math.sin(s * 0.31f + i);
            float on = dark ? (float) Math.max(0, Math.sin(s * (0.9f + (i % 5) * 0.2f) + i * 2.1f)) : 0.5f;
            if (on < 0.05f) continue;
            int color = dark ? 0xFFE8F08A : 0xFFFFF2D8;
            fx.setColor(Scene.alpha(color, (dark ? 0.22f : 0.10f) * on));
            c.drawCircle(x, y, dark ? 9 : 5, fx);
            fx.setColor(Scene.alpha(color, (dark ? 0.85f : 0.35f) * on));
            c.drawCircle(x, y, dark ? 2.4f : 1.8f, fx);
        }
    }

    private void drawStars(Canvas c, float s, float strength) {
        float lift = scene.lift;
        for (int i = 0; i < STARS.length; i++) {
            float[] st = STARS[i];
            // Only in open sky: none in front of a mountain.
            float horizon = land.skylineAt(st[0]) - lift - 10;
            if (st[1] > horizon) continue;
            // Fainter towards the horizon; every other star twinkles on its own slow period.
            float fade = 1f - 0.7f * (st[1] / Math.max(1, 600 - lift));
            float twinkle = i % 2 == 0 ? 1f : 0.6f + 0.4f * (float) Math.sin(s * (0.7f + (i % 7) * 0.13f) + i);
            int a = Math.round(235 * strength * Math.max(0.2f, fade) * twinkle);
            fx.setColor(Color.argb(a, 255, 250, 240));
            c.drawCircle(st[0], st[1], st[2], fx);
            if (st[3] > 0) {
                // The brightest few get a faint cross of light.
                fx.setStrokeWidth(1.2f);
                fx.setColor(Color.argb(a / 3, 255, 250, 240));
                c.drawLine(st[0] - 9, st[1], st[0] + 9, st[1], fx);
                c.drawLine(st[0], st[1] - 9, st[0], st[1] + 9, fx);
            }
        }
    }

    private void drawClouds(Canvas c, float s, float scale) {
        Bitmap[] sprites = clouds;
        if (sprites == null) return;
        fx.setColor(Color.argb(scene.day() ? 220 : 170, 255, 255, 255));
        for (float[] cl : CLOUDS) {
            Bitmap b = sprites[(int) cl[2]];
            float span = W + 700;
            float x = ((cl[0] + s * cl[3]) % span + span) % span - 500;
            c.save();
            c.translate(x, cl[1] - 100);
            c.scale(1 / scale, 1 / scale);
            c.drawBitmap(b, 0, 0, fx);
            c.restore();
        }
    }

    private void drawSmoke(Canvas c, float s) {
        for (int i = 0; i < 4; i++) {
            float t = ((s + i * 2.2f) % 8.8f) / 8.8f;             // 0..1 over a slow rise
            float alpha = t < 0.15f ? t / 0.15f * 0.35f : 0.35f * (1 - (t - 0.15f) / 0.85f);
            float r = 6 * (0.6f + 1.6f * t);
            fx.setColor(Color.argb(Math.round(alpha * 255), 0xDC, 0xD8, 0xE4));
            c.drawCircle(land.smokeX + 26 * t + 6 * (float) Math.sin(t * 6), land.smokeY - 6 - 110 * t, r, fx);
        }
    }

    /** Warm fairy lights: garlands round the fir, and along the eaves. */
    private void drawLights(Canvas c, float s) {
        float x = land.treeX, b = land.treeBase, h = land.treeH;
        int n = 0;
        for (int row = 0; row < 3; row++) {
            float y0 = b - h + h * (0.23f + row * 0.25f), half = (y0 - (b - h)) * 0.36f;
            for (int k = 0; k <= 4; k++, n++) {
                float t = k / 4f;
                float px = x - half + 2 * half * t, py = y0 + h * 0.05f * t - h * 0.02f * (float) Math.sin(t * Math.PI);
                light(c, px, py, s, n);
            }
        }
        for (int k = 0; k < 8; k++, n++) {
            light(c, land.eaveX0 + (land.eaveX1 - land.eaveX0) * k / 7f, land.eaveY, s, n);
        }
    }

    private void light(Canvas c, float x, float y, float s, int i) {
        float on = 0.55f + 0.45f * (float) Math.sin(s * (1.1f + (i % 5) * 0.23f) + i * 1.7f);
        int color = i % 3 == 0 ? 0xFFFFE6A0 : 0xFFFFD27A;
        fx.setColor(Scene.alpha(color, 0.25f * on));
        c.drawCircle(x, y, 7, fx);
        fx.setColor(Scene.alpha(color, 0.6f + 0.4f * on));
        c.drawCircle(x, y, 2.4f, fx);
    }

    private void drawCandles(Canvas c, float s) {
        float[][] candles = land.candles;
        for (int i = 0; i < candles.length; i++) {
            float[] p = candles[i];
            float flicker = 0.08f + 0.07f * (0.5f + 0.5f * (float) Math.sin(s * 7f + i * 2f + Math.sin(s * 2.3f) * 3f));
            fx.setColor((Math.round(flicker * 255) << 24) | 0xFFD070);
            c.drawCircle(p[0], p[1], p[2] * 1.02f, fx);
        }
    }

    /** Three small bats crossing the moon, each on its own slow loop. */
    private void drawBats(Canvas c, float s) {
        fx.setColor(0xFF0A0512);
        for (int i = 0; i < 3; i++) {
            float t = ((s + i * 9f) % (26f + i * 5)) / (26f + i * 5);
            float x = 920 + 950 * t, y = 170 + i * 85 + 34 * (float) Math.sin(t * 19 + i);
            float flap = 0.35f + 0.65f * Math.abs((float) Math.sin(s * 9 + i));
            float span = 24 - i * 4;
            Path b = new Path();
            b.moveTo(x, y);
            b.quadTo(x - span * 0.5f, y - span * flap, x - span, y - span * flap * 0.3f);
            b.quadTo(x - span * 0.45f, y + 2, x, y + 7);
            b.quadTo(x + span * 0.45f, y + 2, x + span, y - span * flap * 0.3f);
            b.quadTo(x + span * 0.5f, y - span * flap, x, y);
            c.drawPath(b, fx);
        }
    }

    /** Easter: blossom petals carried on a light breeze, turning as they fall. */
    private void drawPetals(Canvas c, float s) {
        int[] colors = {0xFFF8C8D8, 0xFFFFFFFF, 0xFFF6D6E8, 0xFFFFF0B0, 0xFFE8D0F4};
        for (int i = 0; i < 60; i++) {
            float depth = (i % 3) / 2f;
            float size = 5.5f + depth * 6f;
            float period = 24 - depth * 8;
            float u = ((s + i * 3.7f) % period) / period;
            float y = -20 + (H + 40) * u;
            float x = ((i * 233 + s * (14 + depth * 10)) % (W + 200)) - 100 + 40 * (float) Math.sin(s * 0.6f + i);
            float turn = s * (40 + (i % 5) * 25) + i * 47;
            c.save();
            c.translate(x, y);
            c.rotate(turn);
            // Flatter as it turns edge-on, like a real petal.
            c.scale(1f, 0.35f + 0.65f * Math.abs((float) Math.cos(Math.toRadians(turn * 1.3))));
            fx.setColor(Scene.alpha(colors[i % colors.length], 0.55f + 0.35f * depth));
            c.drawOval(-size, -size * 0.6f, size, size * 0.6f, fx);
            c.restore();
        }
    }

    private void drawRain(Canvas c, float s) {
        rain.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < 150; i++) {
            float depth = (i % 3) / 2f;                         // 0 far, 1 near
            rain.setStrokeWidth(1.2f + depth * 1.2f);
            rain.setColor(Scene.alpha(0xFFC8D6E6, 0.25f + 0.3f * depth));
            float speed = 1100 + depth * 700 + (i * 37) % 300;
            float len = 18 + depth * 20;
            float y = (i * 137 + s * speed) % (H + 60) - 30;
            float x = ((i * 211) % (W + 200)) - (y * 0.1f);
            c.drawLine(x, y, x - len * 0.12f, y + len, rain);
        }
    }

    private void drawSnow(Canvas c, float s) {
        for (int i = 0; i < 140; i++) {
            float depth = (i % 4) / 3f;                         // 0 far, 1 near
            float r = 1.3f + depth * 3.2f + (i % 3) * 0.3f;
            float speed = 26 + depth * 50;
            float y = (i * 113 + s * speed) % (H + 20) - 10;
            float x = ((i * 233) % W) + (14 + depth * 22) * (float) Math.sin(s * (0.4f + depth * 0.4f) + i);
            fx.setColor(Color.argb(Math.round(110 + depth * 130), 255, 255, 255));
            c.drawCircle(x, y, r, fx);
        }
    }
}
