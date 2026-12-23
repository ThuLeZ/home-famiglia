package com.cosyhome.tv;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/**
 * A card of the Casa row: a small heading with its icon, and under it the family message, the next
 * events or the forecast for the coming days. Zooms with a white ring on focus, as the other tiles;
 * pressing it shows its whole text.
 */
@SuppressLint("ViewConstructor")
final class CasaCard extends FrameLayout {

    static final int AMBER = 0xFFFFC581, SKY = 0xFFA1D5FF, SAND = 0xFFE3C19B;
    private static final int MUTED = Tile.CARD_SUBTEXT;

    /** One day of the forecast column: "Gio", its icon, "11°". */
    static final class Day {
        final String name, temp;
        final int icon, tint;

        Day(String name, int icon, int tint, String temp) {
            this.name = name;
            this.icon = icon;
            this.tint = tint;
            this.temp = temp;
        }
    }

    private final float d;
    private final LinearLayout body;

    private CasaCard(Context ctx, int icon, int tint, String heading, float restAlpha, Runnable action) {
        super(ctx);
        d = getResources().getDisplayMetrics().density;
        final float lift = 8 * d, radius = 12 * d;
        setFocusable(true);
        setClickable(true);
        setBackgroundColor(Tile.CARD);
        setForeground(ctx.getDrawable(R.drawable.tile_ring));
        setAlpha(restAlpha);
        setContentDescription(heading);
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
            }
        });
        setClipToOutline(true);

        LinearLayout column = new LinearLayout(ctx);
        column.setOrientation(LinearLayout.VERTICAL);
        int padH = Math.round(12 * d), padV = Math.round(10 * d);
        column.setPadding(padH, padV, padH, padV);

        LinearLayout head = new LinearLayout(ctx);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView mark = new ImageView(ctx);
        mark.setImageResource(icon);
        mark.setImageTintList(ColorStateList.valueOf(tint));
        int size = Math.round(16 * d);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(size, size);
        mlp.setMarginEnd(Math.round(8 * d));
        head.addView(mark, mlp);
        head.addView(text(heading, 12f, 600, MUTED));
        column.addView(head);

        body = new LinearLayout(ctx);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setGravity(Gravity.CENTER_VERTICAL);
        column.addView(body, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        addView(column, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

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

    /**
     * The family message in quotes, in a serif like a note left on the table. A last line that starts
     * with a dash ("— Mamma") is shown under it, as who wrote it.
     */
    static CasaCard message(Context ctx, String heading, String message, float restAlpha, Runnable action) {
        CasaCard c = new CasaCard(ctx, R.drawable.ic_chat, AMBER, heading, restAlpha, action);
        String text = message.trim(), signature = null;
        int nl = text.lastIndexOf('\n');
        if (nl > 0) {
            String last = text.substring(nl + 1).trim();
            if (last.startsWith("—") || last.startsWith("–") || last.startsWith("-")) {
                signature = last.replaceFirst("^[—–-]+\\s*", "");
                text = text.substring(0, nl).trim();
            }
        }
        TextView quote = c.text("“" + text.replace('\n', ' ') + "”", 14f, 0, 0xFFFFFFFF);
        quote.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        quote.setSingleLine(false);
        quote.setMaxLines(signature == null ? 2 : 1);
        quote.setLineSpacing(0f, 1.05f);
        c.body.addView(quote);
        if (signature != null && !signature.isEmpty()) c.line(signature, 12f, 400, MUTED, 4);
        return c;
    }

    /** The next events, the first one brighter: "Domani 18:30 Calcetto". */
    static CasaCard events(Context ctx, String heading, List<String> events, float restAlpha, Runnable action) {
        CasaCard c = new CasaCard(ctx, R.drawable.ic_calendar, SKY, heading, restAlpha, action);
        for (int i = 0; i < events.size(); i++) {
            c.line(events.get(i), 12f, i == 0 ? 600 : 400, i == 0 ? 0xFFFFFFFF : MUTED, i == 0 ? 0 : 4);
        }
        return c;
    }

    /**
     * Jarvis's summary of the house: the first line brighter ("19.5° in casa · 2 luci accese"), then
     * windows, sun and battery. OK opens Jarvis.
     */
    static CasaCard jarvis(Context ctx, String heading, String first, String second, float restAlpha, Runnable action) {
        CasaCard c = new CasaCard(ctx, R.drawable.ic_home, AMBER, heading, restAlpha, action);
        c.line(first, 14f, 600, 0xFFFFFFFF, 0);
        // Una riga per gruppo di dati (finestre, energia): niente dati tagliati con i puntini.
        if (second != null) for (String r : second.split("\n")) if (!r.isEmpty()) c.line(r, 12f, 400, MUTED, 6);
        return c;
    }

    /** The coming days side by side: the day, its sky, the highest temperature. */
    static CasaCard forecast(Context ctx, String heading, int icon, List<Day> days, float restAlpha, Runnable action) {
        CasaCard c = new CasaCard(ctx, icon, SAND, heading, restAlpha, action);
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (Day day : days) {
            LinearLayout col = new LinearLayout(ctx);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            TextView name = c.text(day.name, 11f, 500, MUTED);
            name.setGravity(Gravity.CENTER);
            col.addView(name);
            ImageView sky = new ImageView(ctx);
            sky.setImageResource(day.icon);
            sky.setImageTintList(ColorStateList.valueOf(day.tint));
            int size = Math.round(16 * c.d);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(size, size);
            slp.topMargin = slp.bottomMargin = Math.round(2 * c.d);
            col.addView(sky, slp);
            TextView temp = c.text(day.temp, 12f, 600, 0xFFFFFFFF);
            temp.setFontFeatureSettings("tnum");
            temp.setGravity(Gravity.CENTER);
            col.addView(temp);
            row.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = Math.round(4 * c.d);
        c.body.addView(row, rlp);
        return c;
    }

    /** The colour of a forecast icon: amber sun, blue rain and snow, sand clouds. */
    static int tintFor(int icon) {
        if (icon == R.drawable.ic_w_sun) return AMBER;
        if (icon == R.drawable.ic_w_rain || icon == R.drawable.ic_w_snow || icon == R.drawable.ic_w_storm) return SKY;
        return SAND;
    }

    private void line(String s, float sp, int weight, int color, int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Math.round(topDp * d);
        body.addView(text(s, sp, weight, color), lp);
    }

    private TextView text(String s, float sp, int weight, int color) {
        TextView t = new TextView(getContext());
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(sp);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setIncludeFontPadding(false);
        if (weight > 0) {
            t.setTypeface(getResources().getFont(R.font.outfit));
            t.setFontVariationSettings("'wght' " + weight);
        }
        return t;
    }
}
