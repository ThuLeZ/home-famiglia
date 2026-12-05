package com.cosyhome.tv;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

import java.util.Random;

/**
 * A frame around the family's photos for the feast days: a fir garland with baubles and twinkling
 * lights at Christmas, cobwebs, bats and glowing pumpkins at Halloween, a wreath of spring flowers
 * with painted eggs at Easter. Nothing in other seasons. The still part is painted once per size;
 * only the lights, the bats and the butterfly are drawn each frame, about 20 times a second.
 */
final class SeasonFrame extends View {

    private static final float W = 1920, H = 1080;
    /** How far the frame reaches into the photo, on the 1920×1080 design canvas. */
    static final float BAND = 70;
    private static final long FRAME_MS = 50;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Season season;
    private Bitmap still;
    private boolean running;
    /** Points along the garland where the Christmas lights hang, design units. */
    private float[][] lights;

    SeasonFrame(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    static boolean framed(Season s) {
        return s == Season.CHRISTMAS || s == Season.HALLOWEEN || s == Season.EASTER;
    }

    /** The season to dress the photos for; the frame hides itself outside the feast days. */
    void setSeason(Season s) {
        if (s == season) return;
        season = s;
        if (still != null) still.recycle();
        still = null;
        setVisibility(framed(s) ? VISIBLE : GONE);
        invalidate();
    }

    void setRunning(boolean on) {
        running = on;
        if (on) invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        if (still != null) still.recycle();
        still = null;
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        running = false;
        if (still != null) still.recycle();
        still = null;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (!framed(season) || getWidth() == 0) return;
        if (still == null) {
            still = Bitmap.createBitmap(getWidth(), getHeight(), Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(still);
            c.scale(getWidth() / W, getHeight() / H);
            paintStill(c);
        }
        canvas.drawBitmap(still, 0, 0, null);
        canvas.save();
        canvas.scale(getWidth() / W, getHeight() / H);
        float t = SystemClock.uptimeMillis() / 1000f;
        switch (season) {
            case CHRISTMAS:
                twinkle(canvas, t);
                break;
            case HALLOWEEN:
                bats(canvas, t);
                pumpkinGlow(canvas, t);
                break;
            default:
                butterfly(canvas, t);
        }
        canvas.restore();
        if (running) postInvalidateDelayed(FRAME_MS);
    }

    private void paintStill(Canvas c) {
        shade(c);
        switch (season) {
            case CHRISTMAS:
                christmas(c);
                break;
            case HALLOWEEN:
                halloween(c);
                break;
            default:
                easter(c);
        }
    }

    /** A soft shadow just inside the frame, so the photo sits a little behind it. */
    private void shade(Canvas c) {
        float in = BAND, depth = 46;
        int dark = season == Season.HALLOWEEN ? 0x99000000 : 0x55000000;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF000000);
        paint.setShader(new LinearGradient(0, in, 0, in + depth, dark, 0, Shader.TileMode.CLAMP));
        c.drawRect(in, in, W - in, in + depth, paint);
        paint.setShader(new LinearGradient(0, H - in, 0, H - in - depth, dark, 0, Shader.TileMode.CLAMP));
        c.drawRect(in, H - in - depth, W - in, H - in, paint);
        paint.setShader(new LinearGradient(in, 0, in + depth, 0, dark, 0, Shader.TileMode.CLAMP));
        c.drawRect(in, in, in + depth, H - in, paint);
        paint.setShader(new LinearGradient(W - in, 0, W - in - depth, 0, dark, 0, Shader.TileMode.CLAMP));
        c.drawRect(W - in - depth, in, W - in, H - in, paint);
        paint.setShader(null);
    }

    /** The path round the middle of the band, from the top-left corner clockwise. */
    private static Path loop(float inset) {
        Path p = new Path();
        p.addRect(inset, inset, W - inset, H - inset, Path.Direction.CW);
        return p;
    }

    /** Calls {@code at} every {@code step} along the band's middle, with the position. */
    private static void along(float inset, float step, Random r, Visitor at) {
        PathMeasure m = new PathMeasure(loop(inset), true);
        float[] pos = new float[2];
        for (float d = 0; d < m.getLength(); d += step) {
            m.getPosTan(d, pos, null);
            at.visit(pos[0], pos[1], r);
        }
    }

    private interface Visitor {
        void visit(float x, float y, Random r);
    }

    // ---- Christmas ---------------------------------------------------------------------------------

    private void christmas(Canvas c) {
        float mid = BAND / 2;
        Random r = new Random(5);
        // A deep green bed, then the fir needles in three greens, darker underneath.
        paint.setColor(0xFF12301E);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(BAND + 6);
        c.drawPath(loop(mid), paint);
        paint.setStrokeCap(Paint.Cap.ROUND);
        int[][] greens = {{0xFF163D24, 0xFF1C4A2C}, {0xFF2A6238, 0xFF2F6E40}, {0xFF4A8A52, 0xFF5E9E62}};
        float[] widths = {3.2f, 2.6f, 2f};
        for (int layer = 0; layer < 3; layer++) {
            int[] g = greens[layer];
            float wdt = widths[layer];
            along(mid, 2.2f, r, (x, y, rr) -> {
                float a = rr.nextFloat() * 6.283f, len = 16 + rr.nextFloat() * 22;
                float jx = (rr.nextFloat() - 0.5f) * BAND * 0.55f, jy = (rr.nextFloat() - 0.5f) * BAND * 0.55f;
                paint.setStrokeWidth(wdt);
                paint.setColor(g[rr.nextInt(2)]);
                c.drawLine(x + jx, y + jy, x + jx + (float) Math.cos(a) * len, y + jy + (float) Math.sin(a) * len, paint);
            });
        }
        // A dusting of snow on the needles.
        paint.setStyle(Paint.Style.FILL);
        along(mid, 9, r, (x, y, rr) -> {
            if (rr.nextFloat() < 0.5f) return;
            paint.setColor(Scene.alpha(0xFFFFFFFF, 0.55f + rr.nextFloat() * 0.35f));
            c.drawCircle(x + (rr.nextFloat() - 0.5f) * BAND * 0.8f, y + (rr.nextFloat() - 0.5f) * BAND * 0.8f,
                    1.2f + rr.nextFloat() * 2.2f, paint);
        });
        // Clusters of red berries, and baubles here and there, each with a highlight.
        along(mid, 74, r, (x, y, rr) -> {
            float bx = x + (rr.nextFloat() - 0.5f) * 30, by = y + (rr.nextFloat() - 0.5f) * 30;
            for (int k = 0; k < 3; k++) {
                float ox = bx + (k - 1) * 7, oy = by + (k == 1 ? -6 : 0);
                paint.setColor(0xFFB3121E);
                c.drawCircle(ox, oy, 5.5f, paint);
                paint.setColor(0x88FFFFFF);
                c.drawCircle(ox - 1.8f, oy - 1.8f, 1.6f, paint);
            }
        });
        int[] baubles = {0xFFC8202C, 0xFFD9A53A, 0xFF1F5FA8, 0xFFE8E2D4};
        r = new Random(7);
        int i = 0;
        PathMeasure m = new PathMeasure(loop(mid), true);
        float[] pos = new float[2];
        for (float d = 110; d < m.getLength(); d += 230) {
            m.getPosTan(d, pos, null);
            bauble(c, pos[0] + (r.nextFloat() - 0.5f) * 18, pos[1] + (r.nextFloat() - 0.5f) * 18,
                    15 + r.nextFloat() * 6, baubles[i++ % baubles.length]);
        }
        // Red bows in the corners.
        bow(c, mid, mid, 0xFFC0121F);
        bow(c, W - mid, mid, 0xFFC0121F);
        bow(c, mid, H - mid, 0xFFC0121F);
        bow(c, W - mid, H - mid, 0xFFC0121F);
        // Where the fairy lights sit, for the frames to come.
        Random lr = new Random(11);
        java.util.List<float[]> spots = new java.util.ArrayList<>();
        along(mid, 52, lr, (x, y, rr) -> spots.add(new float[]{
                x + (rr.nextFloat() - 0.5f) * BAND * 0.6f, y + (rr.nextFloat() - 0.5f) * BAND * 0.6f,
                rr.nextFloat() * 6.283f, rr.nextInt(4)}));
        lights = spots.toArray(new float[0][]);
        paint.setStyle(Paint.Style.FILL);
    }

    private void bauble(Canvas c, float x, float y, float rad, int color) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFB8A060);
        c.drawRect(x - rad * 0.28f, y - rad * 1.18f, x + rad * 0.28f, y - rad * 0.88f, paint);
        paint.setColor(0xFF000000);
        paint.setShader(new RadialGradient(x - rad * 0.35f, y - rad * 0.4f, rad * 1.5f,
                new int[]{Scene.mix(color, 0xFFFFFFFF, 0.45f), color, Scene.mix(color, 0xFF000000, 0.45f)},
                new float[]{0, 0.45f, 1}, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, rad, paint);
        paint.setShader(null);
        paint.setColor(0xCCFFFFFF);
        c.drawOval(x - rad * 0.55f, y - rad * 0.62f, x - rad * 0.15f, y - rad * 0.32f, paint);
    }

    private void bow(Canvas c, float x, float y, int color) {
        paint.setStyle(Paint.Style.FILL);
        int dark = Scene.mix(color, 0xFF000000, 0.35f);
        // Two tails, two loops, a knot.
        Path tail = new Path();
        tail.moveTo(x - 4, y + 4);
        tail.lineTo(x - 22, y + 44);
        tail.lineTo(x - 12, y + 40);
        tail.lineTo(x - 8, y + 50);
        tail.close();
        paint.setColor(dark);
        c.drawPath(tail, paint);
        tail.reset();
        tail.moveTo(x + 4, y + 4);
        tail.lineTo(x + 22, y + 44);
        tail.lineTo(x + 12, y + 40);
        tail.lineTo(x + 8, y + 50);
        tail.close();
        c.drawPath(tail, paint);
        for (int s = -1; s <= 1; s += 2) {
            Path loop = new Path();
            loop.moveTo(x, y);
            loop.cubicTo(x + s * 18, y - 28, x + s * 44, y - 16, x + s * 38, y + 2);
            loop.cubicTo(x + s * 34, y + 16, x + s * 16, y + 10, x, y);
            paint.setColor(color);
            c.drawPath(loop, paint);
            paint.setColor(Scene.alpha(0xFFFFFFFF, 0.25f));
            c.drawOval(x + s * 16 - 6, y - 14, x + s * 16 + 6, y - 9, paint);
        }
        paint.setColor(dark);
        c.drawCircle(x, y, 8, paint);
        paint.setColor(color);
        c.drawCircle(x - 1, y - 1, 6, paint);
    }

    private static final int[] LIGHTS = {0xFFFFE08A, 0xFFFF6A5A, 0xFF8AFFA0, 0xFFFFF4D8};

    private void twinkle(Canvas c, float t) {
        if (lights == null) return;
        paint.setStyle(Paint.Style.FILL);
        for (float[] l : lights) {
            float on = 0.55f + 0.45f * (float) Math.sin(t * 2.1f + l[2]);
            on *= on;
            int color = LIGHTS[(int) l[3]];
            paint.setColor(0xFF000000);
            paint.setShader(new RadialGradient(l[0], l[1], 16, Scene.alpha(color, 0.6f * on), 0, Shader.TileMode.CLAMP));
            c.drawCircle(l[0], l[1], 16, paint);
            paint.setShader(null);
            paint.setColor(Scene.mix(Scene.mix(color, 0xFF000000, 0.5f), Scene.mix(color, 0xFFFFFFFF, 0.5f), on));
            c.drawCircle(l[0], l[1], 3.6f, paint);
        }
    }

    // ---- Halloween ---------------------------------------------------------------------------------

    private void halloween(Canvas c) {
        // A band of night with a ragged inner edge, warmed by an orange glow from inside.
        Random r = new Random(13);
        Path band = new Path();
        band.setFillType(Path.FillType.EVEN_ODD);
        band.addRect(0, 0, W, H, Path.Direction.CW);
        band.addPath(ragged(r, BAND));
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xF2140A1E);
        c.drawPath(band, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(5);
        paint.setColor(0x66FF8A1E);
        c.drawPath(ragged(new Random(13), BAND), paint);
        paint.setStyle(Paint.Style.FILL);
        // Little stars in the band.
        for (int i = 0; i < 70; i++) {
            float x = r.nextFloat() * W, y = r.nextFloat() * H;
            if (x > BAND * 0.8f && x < W - BAND * 0.8f && y > BAND * 0.8f && y < H - BAND * 0.8f) continue;
            paint.setColor(Scene.alpha(0xFFFFF0C8, 0.3f + r.nextFloat() * 0.5f));
            c.drawCircle(x, y, 0.8f + r.nextFloat() * 1.4f, paint);
        }
        web(c, 0, 0, 1, 1, 300);
        web(c, W, 0, -1, 1, 250);
        // A spider on its thread from the left web.
        paint.setColor(0xAAE8E0F0);
        paint.setStrokeWidth(1.4f);
        c.drawLine(176, 120, 176, 248, paint);
        spider(c, 176, 256);
        // Pumpkins and a lantern in the bottom corners.
        Scene s = new Scene();
        s.season = Season.HALLOWEEN;
        s.phase = SceneView.Phase.NIGHT;
        s.pumpkin(c, 92, H - 66, 46, 0);
        s.pumpkin(c, 170, H - 44, 30, 2);
        s.pumpkin(c, W - 104, H - 62, 50, 1);
        s.pumpkin(c, W - 190, H - 40, 26, 0);
    }

    /** The inner edge of the Halloween band, wobbling in and out. */
    private static Path ragged(Random r, float in) {
        Path p = new Path();
        float[][] side = {{in, in, W - in, in}, {W - in, in, W - in, H - in}, {W - in, H - in, in, H - in}, {in, H - in, in, in}};
        p.moveTo(in, in);
        for (float[] e : side) {
            float len = (float) Math.hypot(e[2] - e[0], e[3] - e[1]);
            float nx = -(e[3] - e[1]) / len, ny = (e[2] - e[0]) / len;
            for (float d = 30; d <= len; d += 30) {
                float f = d / len, wob = (r.nextFloat() - 0.3f) * 16;
                p.lineTo(e[0] + (e[2] - e[0]) * f + nx * wob, e[1] + (e[3] - e[1]) * f + ny * wob);
            }
        }
        p.close();
        return p;
    }

    /** A cobweb in a corner: spokes and sagging rings. */
    private void web(Canvas c, float x, float y, int sx, int sy, float size) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(0x99E8E0F0);
        paint.setStrokeWidth(1.6f);
        int spokes = 7;
        float[][] ends = new float[spokes][];
        for (int i = 0; i < spokes; i++) {
            double a = Math.toRadians(i * 90.0 / (spokes - 1));
            float len = size * (0.85f + 0.15f * (float) Math.sin(i * 2.3));
            ends[i] = new float[]{(float) Math.cos(a), (float) Math.sin(a), len};
            c.drawLine(x, y, x + sx * ends[i][0] * len, y + sy * ends[i][1] * len, paint);
        }
        for (float ring = 0.2f; ring < 1f; ring += 0.17f) {
            Path p = new Path();
            for (int i = 0; i < spokes; i++) {
                float px = x + sx * ends[i][0] * ends[i][2] * ring, py = y + sy * ends[i][1] * ends[i][2] * ring;
                if (i == 0) {
                    p.moveTo(px, py);
                } else {
                    float qx = x + sx * ends[i - 1][0] * ends[i - 1][2] * ring, qy = y + sy * ends[i - 1][1] * ends[i - 1][2] * ring;
                    // The thread sags towards the corner between two spokes.
                    p.quadTo((px + qx) / 2 - sx * 8 * ring, (py + qy) / 2 - sy * 8 * ring, px, py);
                }
            }
            c.drawPath(p, paint);
        }
        paint.setStyle(Paint.Style.FILL);
    }

    private void spider(Canvas c, float x, float y) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2.4f);
        paint.setColor(0xFF0C0610);
        for (int s = -1; s <= 1; s += 2) {
            for (int k = 0; k < 4; k++) {
                float a = -0.7f + k * 0.45f;
                float kx = x + s * 14, ky = y + a * 12;
                c.drawLine(x, y, kx, ky - 6, paint);
                c.drawLine(kx, ky - 6, kx + s * 8, ky + 8, paint);
            }
        }
        paint.setStyle(Paint.Style.FILL);
        c.drawCircle(x, y + 2, 9, paint);
        c.drawCircle(x, y - 8, 6, paint);
        paint.setColor(0xFFFF6A20);
        c.drawCircle(x - 2.2f, y - 9, 1.4f, paint);
        c.drawCircle(x + 2.2f, y - 9, 1.4f, paint);
    }

    /** Three bats flitting along the top of the frame. */
    private void bats(Canvas c, float t) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF06030A);
        for (int i = 0; i < 3; i++) {
            float speed = 60 + i * 18, span = W + 200;
            float x = (i * 640 + t * speed) % span - 100;
            float y = 34 + 10 * (float) Math.sin(t * 1.7f + i * 2) + (i == 1 ? 0 : 6);
            float flap = (float) Math.sin(t * 11 + i * 1.3f);
            bat(c, x, y, 22 - i * 3, flap);
        }
    }

    private void bat(Canvas c, float x, float y, float s, float flap) {
        Path p = new Path();
        float tip = -s * 0.9f * flap;
        p.moveTo(x, y);
        p.quadTo(x - s * 0.8f, y - s * 0.3f + tip * 0.5f, x - s * 2f, y + tip);
        p.quadTo(x - s * 1.4f, y + s * 0.15f, x - s * 1.2f, y + s * 0.5f);
        p.quadTo(x - s * 0.8f, y + s * 0.2f, x - s * 0.5f, y + s * 0.55f);
        p.quadTo(x - s * 0.3f, y + s * 0.3f, x, y + s * 0.45f);
        p.quadTo(x + s * 0.3f, y + s * 0.3f, x + s * 0.5f, y + s * 0.55f);
        p.quadTo(x + s * 0.8f, y + s * 0.2f, x + s * 1.2f, y + s * 0.5f);
        p.quadTo(x + s * 1.4f, y + s * 0.15f, x + s * 2f, y + tip);
        p.quadTo(x + s * 0.8f, y - s * 0.3f + tip * 0.5f, x, y);
        c.drawPath(p, paint);
        c.drawCircle(x, y + s * 0.1f, s * 0.32f, paint);
    }

    /** The candles inside the pumpkins, flickering. */
    private void pumpkinGlow(Canvas c, float t) {
        float[][] at = {{92, H - 66, 46}, {W - 104, H - 62, 50}, {170, H - 44, 30}, {W - 190, H - 40, 26}};
        for (int i = 0; i < at.length; i++) {
            float f = 0.75f + 0.15f * (float) Math.sin(t * 9 + i) + 0.1f * (float) Math.sin(t * 23 + i * 3);
            float rad = at[i][2] * 2.2f;
            paint.setColor(0xFF000000);
            paint.setShader(new RadialGradient(at[i][0], at[i][1], rad, Scene.alpha(0xFFFF9A2A, 0.35f * f), 0,
                    Shader.TileMode.CLAMP));
            c.drawCircle(at[i][0], at[i][1], rad, paint);
        }
        paint.setShader(null);
    }

    // ---- Easter ------------------------------------------------------------------------------------

    private static final int[][] FLOWERS = {
            {0xFFF8C8D8, 0xFFF2A8C0}, {0xFFFFFFFF, 0xFFF0ECF4}, {0xFFFFF0A8, 0xFFFFE070},
            {0xFFE2CCF4, 0xFFCDB0EC}, {0xFFCDE6FA, 0xFFB0D4F4},
    };

    private void easter(Canvas c) {
        float mid = BAND / 2;
        // A soft cream band, then leaves all round, then flowers on them.
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(BAND + 6);
        paint.setColor(0xFFF6F2E6);
        c.drawPath(loop(mid), paint);
        paint.setStyle(Paint.Style.FILL);
        Random r = new Random(17);
        int[] leaves = {0xFF7FB069, 0xFF9CC97C, 0xFF5E9450, 0xFFB4D98E};
        along(mid, 9, r, (x, y, rr) -> {
            float a = rr.nextFloat() * 360, len = 14 + rr.nextFloat() * 10;
            float jx = (rr.nextFloat() - 0.5f) * BAND * 0.7f, jy = (rr.nextFloat() - 0.5f) * BAND * 0.7f;
            c.save();
            c.rotate(a, x + jx, y + jy);
            paint.setColor(leaves[rr.nextInt(leaves.length)]);
            c.drawOval(x + jx, y + jy - len * 0.28f, x + jx + len * 1.6f, y + jy + len * 0.28f, paint);
            c.restore();
        });
        along(mid, 30, r, (x, y, rr) -> flower(c, x + (rr.nextFloat() - 0.5f) * BAND * 0.6f,
                y + (rr.nextFloat() - 0.5f) * BAND * 0.6f, 9 + rr.nextFloat() * 7, FLOWERS[rr.nextInt(FLOWERS.length)],
                rr.nextFloat() * 72));
        // Painted eggs nestled in the bottom corners, a ribbon bow at the top.
        egg(c, 66, H - 84, 36, 0xFFF4A8C4, 0xFFFFFFFF, -12);
        egg(c, 140, H - 52, 28, 0xFF98C8F0, 0xFFFFF0A8, 10);
        egg(c, W - 70, H - 84, 36, 0xFFFFD86A, 0xFFD88AD0, 12);
        egg(c, W - 146, H - 50, 28, 0xFFB4E09A, 0xFFF4A8C4, -8);
        bow(c, W / 2, mid - 4, 0xFFEFA2BE);
    }

    private void flower(Canvas c, float x, float y, float rad, int[] col, float turn) {
        paint.setStyle(Paint.Style.FILL);
        for (int k = 0; k < 5; k++) {
            double a = Math.toRadians(turn + k * 72);
            float px = x + (float) Math.cos(a) * rad * 0.55f, py = y + (float) Math.sin(a) * rad * 0.55f;
            paint.setColor(k % 2 == 0 ? col[0] : col[1]);
            c.drawCircle(px, py, rad * 0.5f, paint);
        }
        paint.setColor(0xFFF2B640);
        c.drawCircle(x, y, rad * 0.3f, paint);
    }

    private void egg(Canvas c, float x, float y, float s, int color, int stripe, float tilt) {
        c.save();
        c.rotate(tilt, x, y);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x33000000);
        c.drawOval(x - s * 0.8f, y + s * 1.05f, x + s * 0.8f, y + s * 1.35f, paint);
        Path egg = new Path();
        egg.addOval(x - s * 0.78f, y - s * 1.1f, x + s * 0.78f, y + s * 1.2f, Path.Direction.CW);
        paint.setColor(0xFF000000);
        paint.setShader(new RadialGradient(x - s * 0.3f, y - s * 0.5f, s * 1.8f, Scene.mix(color, 0xFFFFFFFF, 0.4f),
                Scene.mix(color, 0xFF000000, 0.15f), Shader.TileMode.CLAMP));
        c.drawPath(egg, paint);
        paint.setShader(null);
        c.save();
        c.clipPath(egg);
        paint.setColor(stripe);
        c.drawRect(x - s, y - s * 0.12f, x + s, y + s * 0.12f, paint);
        for (int k = -2; k <= 2; k++) c.drawCircle(x + k * s * 0.34f, y - s * 0.45f, s * 0.08f, paint);
        Path zig = new Path();
        zig.moveTo(x - s, y + s * 0.45f);
        for (int k = 0; k < 8; k++) zig.lineTo(x - s + (k + 0.5f) * s * 0.25f, y + s * (k % 2 == 0 ? 0.3f : 0.55f));
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(s * 0.07f);
        c.drawPath(zig, paint);
        paint.setStyle(Paint.Style.FILL);
        c.restore();
        c.restore();
    }

    /** A butterfly drifting round the flower frame. */
    private void butterfly(Canvas c, float t) {
        PathMeasure m = new PathMeasure(loop(BAND / 2), true);
        float[] pos = new float[2];
        m.getPosTan((t * 40) % m.getLength(), pos, null);
        float x = pos[0] + 18 * (float) Math.sin(t * 1.3f), y = pos[1] + 14 * (float) Math.sin(t * 0.9f);
        float open = 0.35f + 0.65f * Math.abs((float) Math.sin(t * 7));
        paint.setStyle(Paint.Style.FILL);
        for (int s = -1; s <= 1; s += 2) {
            paint.setColor(0xFFF6A23C);
            c.drawOval(x, y - 13, x + s * 15 * open, y + 1, paint);
            paint.setColor(0xFFF8C86A);
            c.drawOval(x, y - 1, x + s * 10 * open, y + 10, paint);
        }
        paint.setColor(0xFF3A2A20);
        c.drawOval(x - 1.6f, y - 11, x + 1.6f, y + 9, paint);
    }
}
