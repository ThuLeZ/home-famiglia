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

    /** A photo set for one kind of land: one resource per phase, a Christmas night if there is one. */
    private static final class Set {
        final int dawn, day, dusk, night, christmasNight;
        final float horizon;
        /** Where the water ends on the right, above {@link #shoreY}; below it the water runs full width. */
        final float waterRight, shoreY;
        /** Where the light on the water comes from, by phase: dawn, day, dusk, night. */
        final float[] lightX;

        Set(int dawn, int day, int dusk, int night, int christmasNight, float horizon, float waterRight, float shoreY,
            float[] lightX) {
            this.dawn = dawn;
            this.day = day;
            this.dusk = dusk;
            this.night = night;
            this.christmasNight = christmasNight;
            this.horizon = horizon;
            this.waterRight = waterRight;
            this.shoreY = shoreY;
            this.lightX = lightX;
        }
    }

    private static Set set(Land.Kind kind) {
        if (kind == Land.Kind.SEA) {
            return new Set(R.drawable.photo_sea_dawn, R.drawable.photo_sea_day, R.drawable.photo_sea_dusk,
                    R.drawable.photo_sea_night, R.drawable.photo_sea_christmas_night,
                    640, 1060, 806, new float[]{1216, 1300, 595, 1444});
        }
        return null;
    }

    /** The picture, until it has been painted into the scene's still; then let go, to spare 8 MB. */
    Bitmap photo;
    final float horizon, waterRight, shoreY, lightX;
    /** Bright warm points in the picture: {x, y, radius, colour}. */
    final List<float[]> lights = new ArrayList<>();
    /** Small bright points in the night sky: {x, y}. */
    final List<float[]> stars = new ArrayList<>();
    /** Whether the top left, under the clock, is light enough for dark type. */
    final boolean lightCorner;

    private Backdrop(Bitmap photo, Set set, int phase) {
        this.photo = photo;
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
    static Backdrop load(Resources res, Land.Kind kind, SceneView.Phase phase, Season season, int width) {
        Set set = set(kind);
        if (set == null || season == Season.HALLOWEEN) return null;
        int id;
        int index;
        switch (phase) {
            case DAWN:
                id = set.dawn;
                index = 0;
                break;
            case DAY:
                id = set.day;
                index = 1;
                break;
            case DUSK:
                id = set.dusk;
                index = 2;
                break;
            default:
                id = season == Season.CHRISTMAS && set.christmasNight != 0 ? set.christmasNight : set.night;
                index = 3;
        }
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inScaled = false;
        o.inPreferredConfig = Bitmap.Config.ARGB_8888;
        // A 720p TV doesn't need the full 1080p picture.
        if (width > 0 && width <= 1280) o.inSampleSize = 2;
        Bitmap b = BitmapFactory.decodeResource(res, id, o);
        return b == null ? null : new Backdrop(b, set, index);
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
