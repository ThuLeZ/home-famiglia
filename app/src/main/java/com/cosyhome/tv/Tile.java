package com.cosyhome.tv;

import android.annotation.SuppressLint;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Outline;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import java.lang.ref.WeakReference;
import java.util.function.Consumer;

/**
 * One app: its icon and its name on a dark warm card, all apps alike so no brand shouts over the
 * others; zooming with a white ring on focus.
 */
@SuppressLint("ViewConstructor")
final class Tile extends FrameLayout {

    static final float FOCUS_SCALE = 1.08f;
    /** The cards' colour: a warm, nearly opaque dark, so they read over any landscape. */
    static final int CARD = 0xE0241F19, CARD_TEXT = 0xFFECE0D7, CARD_SUBTEXT = 0xFFD5C4B3, ACCENT = 0xFFE6A85C;

    final Apps.App app;
    private final boolean compact;
    private final float restAlpha;
    private final float lift;
    private Consumer<Tile> onFocus;

    Tile(Context ctx, Apps.App app, float restAlpha) {
        this(ctx, app, restAlpha, false);
    }

    /**
     * {@code compact}: the short tile of the App preferite row, a smaller logo over the name, as in
     * the design.
     */
    Tile(Context ctx, Apps.App app, float restAlpha, boolean compact) {
        super(ctx);
        this.app = app;
        this.compact = compact;
        this.restAlpha = restAlpha;
        float d = getResources().getDisplayMetrics().density;
        lift = 8 * d;
        setFocusable(true);
        setClickable(true);
        setBackgroundColor(CARD);
        setForeground(ctx.getDrawable(R.drawable.tile_ring));
        setAlpha(restAlpha);
        setContentDescription(app.label);
        final float radius = 12 * d;
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
            }
        });
        setClipToOutline(true);

        if (app.banner != null) {
            showBannerAndLabel(app.banner);
            if (app.banner instanceof Apps.LazyBanner) {
                // A deferred banner that fails to decode falls back to the icon and the name.
                // Through a weak reference: the banner lives on in a static cache, this tile and its
                // activity must not.
                WeakReference<Tile> self = new WeakReference<>(this);
                ((Apps.LazyBanner) app.banner).setOnMissing(icon -> {
                    Tile t = self.get();
                    if (t != null) t.post(() -> t.showIconAndLabel(icon));
                });
            }
        } else {
            showIconAndLabel(app.icon);
        }

        setOnClickListener(v -> launch());
        setOnLongClickListener(v -> {
            // The app's settings page, except in the children's profile.
            if (!Kids.on(getContext())) {
                open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + app.pkg)));
            }
            return true;
        });
        setOnFocusChangeListener((v, focused) -> {
            animate().cancel();
            animate().scaleX(focused ? FOCUS_SCALE : 1f).scaleY(focused ? FOCUS_SCALE : 1f)
                    .alpha(focused ? 1f : restAlpha)
                    .translationZ(focused ? lift : 0f)
                    .setDuration(focused ? 200 : 160)
                    .setInterpolator(new DecelerateInterpolator(2f))
                    .start();
            if (focused && onFocus != null) onFocus.accept(this);
        });
    }

    /** The app's own artwork small, as its logo, with rounded corners, and the name under it. */
    private void showBannerAndLabel(Drawable banner) {
        float d = getResources().getDisplayMetrics().density;
        removeAllViews();
        ImageView logo = new ImageView(getContext());
        logo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        logo.setImageDrawable(banner);
        final float r = 6 * d;
        logo.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), r);
            }
        });
        logo.setClipToOutline(true);
        LayoutParams blp = compact
                ? new LayoutParams((int) (46 * d), (int) (26 * d), Gravity.CENTER_HORIZONTAL | Gravity.TOP)
                : new LayoutParams((int) (64 * d), (int) (36 * d), Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        blp.topMargin = (int) ((compact ? 6 : 10) * d);
        addView(logo, blp);
        addView(label(), labelParams(d));
    }

    private TextView label() {
        TextView label = new TextView(getContext());
        label.setText(app.label);
        label.setTextColor(CARD_TEXT);
        label.setTextSize(compact ? 11.5f : 12.5f);
        label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        label.setSingleLine(true);
        label.setGravity(Gravity.CENTER);
        label.setTypeface(getResources().getFont(R.font.outfit));
        label.setFontVariationSettings("'wght' 500");
        return label;
    }

    private LayoutParams labelParams(float d) {
        LayoutParams llp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        llp.bottomMargin = (int) ((compact ? 5 : 9) * d);
        llp.leftMargin = llp.rightMargin = (int) (6 * d);
        return llp;
    }

    /** The tile for an app with no banner: the icon, and the name under it. */
    private void showIconAndLabel(Drawable icon) {
        float d = getResources().getDisplayMetrics().density;
        removeAllViews();
        ImageView iconView = new ImageView(getContext());
        iconView.setImageDrawable(icon);
        int size = (int) ((compact ? 22 : 26) * d);
        LayoutParams ilp = new LayoutParams(size, size, Gravity.CENTER);
        ilp.bottomMargin = (int) ((compact ? 12 : 11) * d);
        addView(iconView, ilp);
        addView(label(), labelParams(d));
    }

    void setOnTileFocused(Consumer<Tile> listener) {
        onFocus = listener;
    }

    private void launch() {
        Intent i = new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
                .setComponent(app.component)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        if (!open(i)) {
            Toast.makeText(getContext(), getContext().getString(R.string.cant_open, app.label), Toast.LENGTH_SHORT).show();
        }
    }

    private boolean open(Intent i) {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            getContext().startActivity(i);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }
}
