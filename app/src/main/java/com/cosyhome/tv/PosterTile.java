package com.cosyhome.tv;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Outline;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.widget.LinearLayout;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Something you were watching: its poster, its title, and how far through you are. */
@SuppressLint("ViewConstructor")
final class PosterTile extends FrameLayout {

    private static final int MAX_BYTES = 5 * 1024 * 1024;
    private static final ExecutorService LOADER = Executors.newSingleThreadExecutor();
    /** Small enough to keep: six posters at tile size. Cleared when the row changes. */
    private static final Map<String, Bitmap> CACHE = new HashMap<>();

    /** {@code appName}: the app the title is in, shown after the episode; null or empty for none. */
    PosterTile(Context ctx, WatchNext.Item item, String appName, float restAlpha, Runnable action) {
        super(ctx);
        float d = getResources().getDisplayMetrics().density;
        final float lift = 8 * d, radius = 12 * d;
        setFocusable(true);
        setClickable(true);
        setForeground(ctx.getDrawable(R.drawable.tile_ring));
        setAlpha(restAlpha);
        setContentDescription(item.title);
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
            }
        });
        setClipToOutline(true);

        // As in the design: the picture on top, then a thin progress line in the accent colour,
        // then the title and the episode on the card's own dark colour, always readable.
        int label = Math.round(44 * d), pad = Math.round(9 * d);
        setBackgroundColor(Tile.CARD);
        ImageView poster = new ImageView(ctx);
        poster.setScaleType(ImageView.ScaleType.CENTER_CROP);
        LayoutParams plp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT);
        plp.bottomMargin = label;
        addView(poster, plp);
        load(item.poster, poster, (int) (150 * d));

        int bar = Math.round(3 * d);
        if (item.progress > 0) {
            View track = new View(ctx);
            track.setBackgroundColor(0x33FFFFFF);
            LayoutParams tlp = new LayoutParams(LayoutParams.MATCH_PARENT, bar, Gravity.BOTTOM);
            tlp.bottomMargin = label - bar;
            addView(track, tlp);
            View done = new View(ctx) {
                @Override
                protected void onMeasure(int w, int h) {
                    int full = MeasureSpec.getSize(w);
                    setMeasuredDimension(Math.max(bar, Math.round(full * item.progress)), MeasureSpec.getSize(h));
                }
            };
            done.setBackgroundColor(Tile.ACCENT);
            addView(done, new LayoutParams(tlp));
        }

        // The title, and under it the episode and, for a title from another TV, where it was watched.
        LinearLayout text = new LinearLayout(ctx);
        text.setOrientation(LinearLayout.VERTICAL);
        text.setGravity(Gravity.CENTER_VERTICAL);
        text.setPadding(pad, 0, pad, 0);
        text.addView(line(item.title, 12f, 600, 0xFFFFFFFF));
        // "S2 E4 · RaiPlay": the episode, then the app it is in.
        String sub = item.detail;
        if (appName != null && !appName.isEmpty()) sub = sub.isEmpty() ? appName : sub + " · " + appName;
        if (item.from != null && !item.from.isEmpty()) {
            String where = ctx.getString(R.string.watched_on, item.from);
            sub = sub.isEmpty() ? where : sub + " · " + where;
        }
        if (!sub.isEmpty()) {
            TextView detail = line(sub, 11f, 400, Tile.CARD_SUBTEXT);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, -2);
            dlp.topMargin = Math.round(4 * d);
            text.addView(detail, dlp);
        }
        addView(text, new LayoutParams(LayoutParams.MATCH_PARENT, label - (item.progress > 0 ? bar : 0), Gravity.BOTTOM));

        setOnClickListener(v -> action.run());
        setOnFocusChangeListener((v, focused) -> {
            animate().cancel();
            animate().scaleX(focused ? Tile.FOCUS_SCALE : 1f).scaleY(focused ? Tile.FOCUS_SCALE : 1f)
                    .alpha(focused ? 1f : restAlpha)
                    .translationZ(focused ? lift : 0f)
                    .setDuration(focused ? 200 : 160)
                    .setInterpolator(new DecelerateInterpolator(2f))
                    .start();
        });
    }

    private TextView line(String s, float sp, int weight, int color) {
        TextView t = new TextView(getContext());
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(sp);
        t.setSingleLine(true);
        t.setIncludeFontPadding(false);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setTypeface(getResources().getFont(R.font.outfit));
        t.setFontVariationSettings("'wght' " + weight);
        return t;
    }

    /**
     * Web posters only; a missing one leaves the plain tile with its title. Android blocks plain
     * http, so those are asked for over https, which the image servers of the big apps all offer.
     */
    private static void load(String link, ImageView into, int maxWidth) {
        if (link == null) return;
        final String url = link.regionMatches(true, 0, "http://", 0, 7) ? "https://" + link.substring(7) : link;
        if (!url.regionMatches(true, 0, "https://", 0, 8)) return;
        Bitmap cached;
        synchronized (CACHE) {
            cached = CACHE.get(url);
        }
        if (cached != null) {
            into.setImageBitmap(cached);
            return;
        }
        Handler main = new Handler(Looper.getMainLooper());
        LOADER.execute(() -> {
            Bitmap b = fetch(url, maxWidth);
            if (b == null) return;
            synchronized (CACHE) {
                if (CACHE.size() > 24) CACHE.clear();
                CACHE.put(url, b);
            }
            main.post(() -> into.setImageBitmap(b));
        });
    }

    private static Bitmap fetch(String url, int maxWidth) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            if (conn.getResponseCode() != 200) return null;
            byte[] data;
            try (InputStream in = conn.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buf = new byte[16384];
                int n, total = 0;
                while ((n = in.read(buf)) > 0) {
                    total += n;
                    if (total > MAX_BYTES) return null;
                    out.write(buf, 0, n);
                }
                data = out.toByteArray();
            }
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, o);
            o.inJustDecodeBounds = false;
            o.inSampleSize = 1;
            while (o.outWidth / (o.inSampleSize * 2) >= maxWidth) o.inSampleSize *= 2;
            return BitmapFactory.decodeByteArray(data, 0, data.length, o);
        } catch (Exception | OutOfMemoryError e) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
