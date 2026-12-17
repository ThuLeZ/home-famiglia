package com.cosyhome.tv;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Outline;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.function.Consumer;

/**
 * A tile with no app behind it, a channel or a device, as wide as its name: a channel is a pill with
 * its number in amber before its name, a device a rounded chip with its icon. Dark glass at rest; on
 * focus it zooms with a white ring, as the other tiles.
 */
@SuppressLint("ViewConstructor")
final class TextTile extends FrameLayout {

    private static final int GLASS_EDGE = 0x26FFFFFF;
    /** Amber for channel numbers, as in the design. */
    static final int AMBER = 0xFFFFC581, SKY = 0xFFA1D5FF;

    final String label;
    private Consumer<TextTile> onFocus;

    /** A channel: its number, in amber, before its name. */
    TextTile(Context ctx, String number, String name, float restAlpha, Runnable action) {
        this(ctx, number, name, 0, 0, restAlpha, action);
    }

    /** A device: its icon, in {@code tint}, before its name. */
    TextTile(Context ctx, String name, int iconRes, int tint, float restAlpha, Runnable action) {
        this(ctx, null, name, iconRes, tint, restAlpha, action);
    }

    private TextTile(Context ctx, String number, String name, int iconRes, int tint, float restAlpha, Runnable action) {
        super(ctx);
        label = number == null ? name : number + " · " + name;
        float d = getResources().getDisplayMetrics().density;
        final boolean pill = number != null;
        final float lift = 8 * d, corner = 12 * d;
        setFocusable(true);
        setClickable(true);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Tile.CARD);
        bg.setStroke(Math.max(1, Math.round(d)), GLASS_EDGE);
        GradientDrawable ring = new GradientDrawable();
        ring.setStroke(Math.round(2.5f * d), 0xFFFFFFFF);
        ring.setAlpha(0);
        setBackground(bg);
        setForeground(ring);
        setAlpha(restAlpha);
        setContentDescription(label);
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), pill ? view.getHeight() / 2f : corner);
            }
        });
        addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            float radius = pill ? (b - t) / 2f : corner;
            bg.setCornerRadius(radius);
            ring.setCornerRadius(radius);
        });

        LinearLayout line = new LinearLayout(ctx);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setGravity(Gravity.CENTER);
        int pad = Math.round(16 * d);
        line.setPadding(pad, 0, pad, 0);
        if (iconRes != 0) {
            ImageView icon = new ImageView(ctx);
            icon.setImageResource(iconRes);
            icon.setImageTintList(ColorStateList.valueOf(tint));
            int size = Math.round(18 * d);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(size, size);
            ilp.setMarginEnd(Math.round(8 * d));
            line.addView(icon, ilp);
        } else {
            TextView lead = text(number, 13f, 700, AMBER);
            lead.setFontFeatureSettings("tnum");
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            llp.setMarginEnd(Math.round(8 * d));
            line.addView(lead, llp);
        }
        line.addView(text(name, 12f, pill ? 500 : 600, 0xFFFFFFFF), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        addView(line, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT, Gravity.CENTER));

        setOnClickListener(v -> action.run());
        setOnFocusChangeListener((v, focused) -> {
            ring.setAlpha(focused ? 255 : 0);
            animate().cancel();
            animate().scaleX(focused ? Tile.FOCUS_SCALE : 1f).scaleY(focused ? Tile.FOCUS_SCALE : 1f)
                    .alpha(focused ? 1f : restAlpha)
                    .translationZ(focused ? lift : 0f)
                    .setDuration(focused ? 200 : 160)
                    .setInterpolator(new DecelerateInterpolator(2f))
                    .start();
            if (focused && onFocus != null) onFocus.accept(this);
        });
    }

    private TextView text(String s, float sp, int weight, int color) {
        TextView t = new TextView(getContext());
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(sp);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setIncludeFontPadding(false);
        t.setTypeface(getResources().getFont(R.font.outfit));
        t.setFontVariationSettings("'wght' " + weight);
        return t;
    }

    void setOnTileFocused(Consumer<TextTile> listener) {
        onFocus = listener;
    }
}
