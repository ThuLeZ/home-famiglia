package com.cosyhome.tv;

import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;

import java.util.ArrayList;
import java.util.List;

/**
 * A photograph in place of the drawn landscape, one per time of day (made with an image generator
 * from the prompts in the README, every one the same framing), with what the animation needs to
 * know about it: where the horizon is, where the sun or moon lights the water, where the land stops
 * the water. Its lights (windows, street lamps, fairy lights) and stars are found in the picture
 * itself, so they can twinkle each frame. Coordinates are on the 1920x1080 design canvas.
 */
final class Backdrop {

    /**
     * What the animation must know about one land's photos (they all share a framing). The photos
     * themselves are found by name: photo_&lt;land&gt;_&lt;season&gt;_&lt;phase&gt; first (christmas, winter,
     * spring, summer, autumn), then photo_&lt;land&gt;_&lt;phase&gt;; dawn, day, dusk, night.
     */
    private static final class Set {
        final float horizon;
        /** Where the water ends on the right, above {@link #shoreY}; below it the water runs full width. */
        final float waterRight, shoreY;
        /** Where the light on the water comes from, by phase: dawn, day, dusk, night. */
        final float[] lightX;
        /** Christmas garlands along roofs and terraces, as {x0, y0, x1, y1}: drawn when the photo isn't festive. */
        final float[][] garlands;

        Set(float horizon, float waterRight, float shoreY, float[] lightX, float[][] garlands) {
            this.garlands = garlands;
            this.horizon = horizon;
            this.waterRight = waterRight;
            this.shoreY = shoreY;
            this.lightX = lightX;
        }
    }

    private static Set set(Land.Kind kind) {
        if (kind == Land.Kind.SEA) {
            return new Set(640, 1060, 806, new float[]{1216, 1300, 595, 1444}, new float[][]{
                    {1325, 654, 1400, 654}, {1405, 602, 1520, 602}, {1530, 577, 1715, 577}, {1720, 547, 1860, 547},
                    {1632, 630, 1755, 630}, {1760, 635, 1910, 635}, {1430, 505, 1500, 505}, {1570, 462, 1685, 462},
                    {1662, 400, 1760, 400}, {1815, 430, 1915, 430}, {1380, 700, 1630, 700}, {1705, 525, 1725, 525}});
        }
        return null;
    }

    /** The picture, until it has been painted into the scene's still; then let go, to spare 8 MB. */
    Bitmap photo;
    final float horizon, waterRight, shoreY, lightX;
    /** Garlands to light over the photo at Christmas, or none when the photo itself is festive. */
    final float[][] garlands;
    /** Bright warm points in the picture: {x, y, radius, colour}. */
    final List<float[]> lights = new ArrayList<>();
    /** Small bright points in the night sky: {x, y}. */
    final List<float[]> stars = new ArrayList<>();
    /** Whether the top left, under the clock, is light enough for dark type. */
    final boolean lightCorner;

    private Backdrop(Bitmap photo, Set set, int phase, boolean festive, boolean christmas) {
        this.photo = photo;
        garlands = christmas && !festive ? set.garlands : new float[0][];
        horizon = set.horizon;
        waterRight = set.waterRight;
        shoreY = set.shoreY;
        lightX = set.lightX[phase];
        int w = photo.getWidth(), h = photo.getHeight();
        int[] px = new int[w * h];
        photo.getPixels(px, 0, w, 0, 0, w, h);
        float sx = Scene.W / w, sy = Scene.H / h;
        lightCorner = luma(px, w, 0, (int) (80 / sy), (int) (700 / sx), (int) (420 / sy)) > 0.6f;
        find(px, w, h, sx, sy);
    }

    /** The photo for this land and moment, decoded to the screen's size, or null to draw the land. */
    static Backdrop load(Resources res, String pkg, Land.Kind kind, SceneView.Phase phase, Season season, int width) {
        Set set = set(kind);
        if (set == null || season == Season.HALLOWEEN) return null;
        String land = kind.name().toLowerCase(java.util.Locale.ROOT);
        String moment = phase.name().toLowerCase(java.util.Locale.ROOT);
        String time = season.name().toLowerCase(java.util.Locale.ROOT);
        int id = photo(res, pkg, land + "_" + time + "_" + moment);
        boolean festive = id != 0 && season == Season.CHRISTMAS;
        // At Christmas, until there is a festive dusk, the festive night: the lights are already on.
        if (id == 0 && season == Season.CHRISTMAS && phase == SceneView.Phase.DUSK) {
            id = photo(res, pkg, land + "_christmas_night");
            festive = id != 0;
        }
        if (id == 0) id = photo(res, pkg, land + "_" + moment);
        if (id == 0) return null;
        int index = phase.ordinal();   // DAWN, DAY, DUSK, NIGHT
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inScaled = false;
        o.inPreferredConfig = Bitmap.Config.ARGB_8888;
        // A 720p TV doesn't need the full 1080p picture.
        if (width > 0 && width <= 1280) o.inSampleSize = 2;
        Bitmap b = BitmapFactory.decodeResource(res, id, o);
        return b == null ? null : new Backdrop(b, set, index, festive, season == Season.CHRISTMAS);
    }

    private static int photo(Resources res, String pkg, String name) {
        return res.getIdentifier("photo_" + name, "drawable", pkg);
    }

    /** Whether water lies at this point of the design canvas. */
    boolean water(float x, float y) {
        return y > horizon + 4 && (x < waterRight || y > shoreY);
    }

    private static float luma(int[] px, int w, int x0, int y0, int x1, int y1) {
        double sum = 0;
        int n = 0;
        for (int y = y0; y < y1; y += 6) {
            for (int x = x0; x < x1; x += 6) {
                int c = px[y * w + x];
                sum += (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) / 255.0;
                n++;
            }
        }
        return n == 0 ? 0 : (float) (sum / n);
    }

    /**
     * Lights: warm, bright points brighter than what is around them, one per 12-pixel cell, the
     * brightest first. Stars: small bright points in a dark sky above the horizon.
     */
    private void find(int[] px, int w, int h, float sx, float sy) {
        int cell = 12;
        int horizonPx = (int) (horizon / sy);
        boolean[] taken = new boolean[(w / cell + 1) * (h / cell + 1)];
        for (int y = 3; y < h - 3; y += 2) {
            for (int x = 3; x < w - 3; x += 2) {
                int c = px[y * w + x];
                int r = Color.red(c), g = Color.green(c), b = Color.blue(c);
                int lum = (r * 3 + g * 6 + b) / 10;
                int around = lumAt(px, w, x - 3, y) + lumAt(px, w, x + 3, y) + lumAt(px, w, x, y - 3) + lumAt(px, w, x, y + 3);
                int cellIndex = (y / cell) * (w / cell + 1) + x / cell;
                if (taken[cellIndex]) continue;
                boolean warm = r > 215 && g > 140 && b < 170 && r >= g && g > b;
                if (warm && lum > 175 && lum * 4 - around > 120 && y > horizonPx * 0.3f) {
                    taken[cellIndex] = true;
                    if (lights.size() < 160) lights.add(new float[]{x * sx, y * sy, 3 + (lum - 175) / 30f, c});
                } else if (y < horizonPx - 20 && lum > 120 && lum * 4 - around > 200 && stars.size() < 50) {
                    taken[cellIndex] = true;
                    stars.add(new float[]{x * sx, y * sy});
                }
            }
        }
    }

    private static int lumAt(int[] px, int w, int x, int y) {
        int c = px[y * w + x];
        return (Color.red(c) * 3 + Color.green(c) * 6 + Color.blue(c)) / 10;
    }
}
