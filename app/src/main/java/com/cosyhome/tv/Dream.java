package com.cosyhome.tv;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.os.Handler;
import android.os.Looper;
import android.service.dreams.DreamService;
import android.text.format.DateFormat;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * The screensaver: when the TV sits idle, 4K landscape photos from Wikimedia Commons (the default),
 * the Home's seasonal background full screen, alive with its weather, or the family's photos from the NAS folder (HomeFamiglia/Foto), one after another with a
 * slow drift and a crossfade. A small clock moves a little every minute, kind to OLED panels.
 * Chosen in Personalizza → Salvaschermo; install.sh makes it the TV's screensaver.
 */
public class Dream extends DreamService {

    private static final String TAG = "FamigliaDream";
    static final String PREFS = "dream";
    /** LANDSCAPE is the seasonal background now; "landscape", saved before the 4K photos came, becomes those. */
    static final String LANDSCAPE = "seasonal", PHOTOS = "photos", WIKI = "wikimedia";
    private static final long PHOTO_MS = 20_000, MINUTE_MS = 60_000;
    private static final long MAX_PHOTO = 25L * 1024 * 1024;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private SceneView scene;
    private ImageView[] frames;
    /** The feast-day frame round the photos: Christmas, Halloween, Easter. */
    private SeasonFrame border;
    private int front;
    private TextView clock, date;
    private LinearLayout corner;
    private final List<String> photos = new ArrayList<>();
    private final List<WikiPhotos.Photo> wiki = new ArrayList<>();
    /** Title, author and licence of the Wikimedia photo on screen. */
    private TextView credit;
    private int next;
    private volatile boolean running;
    private int shift;

    static String mode(Context ctx) {
        String mode = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("mode", WIKI);
        return "landscape".equals(mode) ? WIKI : mode;
    }

    static void setMode(Context ctx, String mode) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("mode", mode).apply();
    }

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(false);
        setFullscreen(true);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);

        scene = new SceneView(this, null);
        // As on the Home: the season's own background and its effects, no landscape.
        scene.setPlain(true);
        root.addView(scene, new FrameLayout.LayoutParams(-1, -1));
        frames = new ImageView[]{photoView(), photoView()};
        for (ImageView f : frames) root.addView(f, new FrameLayout.LayoutParams(-1, -1));
        border = new SeasonFrame(this, null);
        border.setVisibility(View.GONE);
        root.addView(border, new FrameLayout.LayoutParams(-1, -1));

        float d = getResources().getDisplayMetrics().density;
        corner = new LinearLayout(this);
        corner.setOrientation(LinearLayout.VERTICAL);
        clock = text(64, 300);
        date = text(18, 550);
        corner.addView(clock);
        corner.addView(date);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START);
        lp.setMargins(Math.round(56 * d), 0, 0, Math.round(44 * d));
        root.addView(corner, lp);
        credit = new TextView(this);
        credit.setTextColor(0xD9FFFFFF);
        credit.setTextSize(10f);
        credit.setShadowLayer(6f, 0f, 1f, 0xCC000000);
        credit.setTypeface(getResources().getFont(R.font.outfit));
        credit.setSingleLine(true);
        credit.setEllipsize(android.text.TextUtils.TruncateAt.END);
        credit.setMaxWidth(Math.round(520 * d));
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
        clp.setMargins(0, 0, Math.round(40 * d), Math.round(28 * d));
        root.addView(credit, clp);
        setContentView(root);
    }

    private ImageView photoView() {
        ImageView v = new ImageView(this);
        v.setScaleType(ImageView.ScaleType.CENTER_CROP);
        v.setAlpha(0f);
        return v;
    }

    /** Black letters edged in white, like the Home's clock: they read on any photo. */
    private TextView text(float sp, int weight) {
        OutlinedTextView t = new OutlinedTextView(this, null);
        t.setTextColor(0xFF000000);
        t.setOutline(0xFFFFFFFF, sp > 40 ? 0.035f : 0.08f);
        t.setTextSize(sp);
        t.setTypeface(getResources().getFont(R.font.outfit));
        t.setFontVariationSettings("'wght' " + weight);
        t.setIncludeFontPadding(false);
        return t;
    }

    @Override
    public void onDreamingStarted() {
        super.onDreamingStarted();
        running = true;
        minute.run();
        scene.setRunning(true);
        border.setRunning(true);
        if (PHOTOS.equals(mode(this))) loadPhotos();
        else if (WIKI.equals(mode(this))) loadWiki();
    }

    @Override
    public void onDreamingStopped() {
        super.onDreamingStopped();
        running = false;
        handler.removeCallbacksAndMessages(null);
        scene.setRunning(false);
        border.setRunning(false);
    }

    @Override
    public void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        scene.release();
        for (ImageView f : frames) f.setImageDrawable(null);
    }

    /** The clock, the scene's moment, and a small step for the corner text, once a minute. */
    private final Runnable minute = new Runnable() {
        @Override
        public void run() {
            Date now = new Date();
            Locale locale = Locale.getDefault();
            clock.setText(new SimpleDateFormat(DateFormat.is24HourFormat(Dream.this) ? "HH:mm" : "h:mm", locale).format(now));
            date.setText(new SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM"), locale).format(now));
            Season season = Season.at(now.getTime());
            border.setSeason(season);
            scene.update(Sun.phase(now.getTime(), Place.current(Dream.this)), season,
                    Weather.fx(Dream.this, Weather.snowThreshold(Dream.this)));
            float d = getResources().getDisplayMetrics().density;
            shift = (shift + 1) % 8;
            // Inside the feast-day frame, clear of its pumpkins and eggs in the corners.
            boolean framed = border.getVisibility() == View.VISIBLE;
            corner.setTranslationX((shift % 4) * 6 * d + (framed ? 90 * d : 0));
            corner.setTranslationY(-(shift / 4) * 8 * d - (framed ? 36 * d : 0));
            handler.postDelayed(this, MINUTE_MS - System.currentTimeMillis() % MINUTE_MS + 200);
        }
    };

    // ---- the family's photos ----------------------------------------------------------------------

    /** Lists the photo folder on the NAS; with none to show, the landscape stays. */
    private void loadPhotos() {
        Context app = getApplicationContext();
        new Thread(() -> {
            List<String> found = new ArrayList<>();
            Sync.Config cfg = Sync.config(app);
            if (cfg.usable()) {
                try (Ftp ftp = new Ftp(cfg.hostOnly(), cfg.port(), cfg.user, cfg.password)) {
                    for (String name : ftp.list(photoDir(cfg))) {
                        String n = name.toLowerCase(Locale.ROOT);
                        if (n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png") || n.endsWith(".webp")) {
                            found.add(name);
                        }
                    }
                } catch (Exception e) {
                    Log.w(TAG, "photos: " + e.getMessage());
                }
            }
            Collections.shuffle(found);
            forgetGone(app, found);
            handler.post(() -> {
                photos.clear();
                photos.addAll(found);
                if (running && !photos.isEmpty()) showNext();
            });
        }, "dream-photos").start();
    }

    static String photoDir(Sync.Config cfg) {
        return cfg.dir + "/Foto";
    }

    // ---- Wikimedia's photos -------------------------------------------------------------------------

    /** Today's list; with none (offline the first time), the seasonal background stays. */
    private void loadWiki() {
        Context app = getApplicationContext();
        new Thread(() -> {
            List<WikiPhotos.Photo> found = WikiPhotos.today(app);
            handler.post(() -> {
                wiki.clear();
                wiki.addAll(found);
                if (running && !wiki.isEmpty()) showNextWiki();
            });
        }, "dream-wiki").start();
    }

    private void showNextWiki() {
        if (!running || wiki.isEmpty()) return;
        WikiPhotos.Photo photo = wiki.get(next++ % wiki.size());
        Context app = getApplicationContext();
        int w = getResources().getDisplayMetrics().widthPixels, h = getResources().getDisplayMetrics().heightPixels;
        new Thread(() -> {
            Bitmap b = WikiPhotos.fetch(app, photo, w, h);
            handler.post(() -> {
                if (!running) return;
                if (b != null) {
                    crossfade(b);
                    credit.setText(photo.caption());
                    credit.bringToFront();
                }
                handler.postDelayed(this::showNextWiki, b != null ? PHOTO_MS : 2000);
            });
        }, "dream-wiki-photo").start();
    }

    private void showNext() {
        if (!running || photos.isEmpty()) return;
        String name = photos.get(next++ % photos.size());
        Context app = getApplicationContext();
        int w = getResources().getDisplayMetrics().widthPixels, h = getResources().getDisplayMetrics().heightPixels;
        new Thread(() -> {
            Bitmap b = fetch(app, name, w, h);
            handler.post(() -> {
                if (!running) return;
                if (b != null) crossfade(b);
                handler.postDelayed(this::showNext, b != null ? PHOTO_MS : 2000);
            });
        }, "dream-photo").start();
    }

    /** Fades the new photo in over the old, and lets it drift and grow slowly while it shows. */
    private void crossfade(Bitmap b) {
        ImageView in = frames[1 - front], out = frames[front];
        front = 1 - front;
        in.setImageBitmap(b);
        in.setScaleX(1f);
        in.setScaleY(1f);
        in.setTranslationX(0);
        in.bringToFront();
        border.bringToFront();
        corner.bringToFront();
        in.animate().alpha(1f).setDuration(1800).start();
        out.animate().alpha(0f).setDuration(1800).start();
        // A slow drift and zoom while it shows, the other way each time.
        float d = getResources().getDisplayMetrics().density;
        android.animation.AnimatorSet drift = new android.animation.AnimatorSet();
        drift.playTogether(
                android.animation.ObjectAnimator.ofFloat(in, View.SCALE_X, 1f, 1.08f),
                android.animation.ObjectAnimator.ofFloat(in, View.SCALE_Y, 1f, 1.08f),
                android.animation.ObjectAnimator.ofFloat(in, View.TRANSLATION_X, 0, (next % 2 == 0 ? -1 : 1) * 24 * d));
        drift.setDuration(PHOTO_MS + 2000);
        drift.setInterpolator(new android.view.animation.LinearInterpolator());
        drift.start();
        // The landscape underneath only shows while no photo has arrived.
        scene.setVisibility(View.INVISIBLE);
        scene.setRunning(false);
    }

    /** A photo from the NAS, kept in the cache after the first time, decoded to screen size and upright. Off the main thread. */
    static Bitmap fetch(Context ctx, String name, int w, int h) {
        File dir = new File(ctx.getCacheDir(), "foto");
        File file = new File(dir, name.replaceAll("[^A-Za-z0-9._-]", "_"));
        try {
            if (!file.exists()) {
                Sync.Config cfg = Sync.config(ctx);
                if (!dir.isDirectory() && !dir.mkdirs()) return null;
                try (Ftp ftp = new Ftp(cfg.hostOnly(), cfg.port(), cfg.user, cfg.password)) {
                    byte[] data = ftp.getLarge(photoDir(cfg) + "/" + name, MAX_PHOTO);
                    if (data == null) return null;
                    File tmp = new File(dir, file.getName() + ".part");
                    try (FileOutputStream out = new FileOutputStream(tmp)) {
                        out.write(data);
                    }
                    if (!tmp.renameTo(file)) return null;
                }
            }
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getPath(), o);
            o.inJustDecodeBounds = false;
            o.inSampleSize = 1;
            while (o.outWidth / (o.inSampleSize * 2) >= w && o.outHeight / (o.inSampleSize * 2) >= h) o.inSampleSize *= 2;
            Bitmap b = BitmapFactory.decodeFile(file.getPath(), o);
            if (b == null) return null;
            int rotation = 0;
            try {
                switch (new ExifInterface(file.getPath()).getAttributeInt(ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL)) {
                    case ExifInterface.ORIENTATION_ROTATE_90:
                        rotation = 90;
                        break;
                    case ExifInterface.ORIENTATION_ROTATE_180:
                        rotation = 180;
                        break;
                    case ExifInterface.ORIENTATION_ROTATE_270:
                        rotation = 270;
                        break;
                    default:
                }
            } catch (Exception ignored) {
                // Not a JPEG, or no EXIF: take it as it is.
            }
            if (rotation == 0) return b;
            Matrix m = new Matrix();
            m.postRotate(rotation);
            return Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
        } catch (Exception | OutOfMemoryError e) {
            Log.w(TAG, "photo " + name + ": " + e);
            return null;
        }
    }

    /** Drops cached copies of photos no longer on the NAS, so the cache follows the folder. */
    private static void forgetGone(Context ctx, List<String> names) {
        if (names.isEmpty()) return;   // unreachable NAS: keep what we have
        java.util.Set<String> keep = new java.util.HashSet<>();
        for (String n : names) keep.add(n.replaceAll("[^A-Za-z0-9._-]", "_"));
        File[] files = new File(ctx.getCacheDir(), "foto").listFiles();
        if (files == null) return;
        for (File f : files) {
            //noinspection ResultOfMethodCallIgnored
            if (!keep.contains(f.getName())) f.delete();
        }
    }
}
