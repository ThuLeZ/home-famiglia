package com.cosyhome.tv.casa;

import com.cosyhome.tv.R;

import android.content.Context;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * One settings row: a name with a line saying what it does on the left, its value on the right. OK runs onClick;
 * Left and Right run onStep with -1 or +1, held keys repeat. A row with a bar draws its value as a slider.
 */
final class Row extends LinearLayout {
    interface Step {
        void step(int direction);
    }

    private final TextView value;
    private final TextView desc;
    private final View fill;
    private final View rest;

    Row(Context context, String name, String description, boolean bar, Runnable onClick, Step onStep) {
        super(context);
        float dp = context.getResources().getDisplayMetrics().density;
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        int ph = Math.round(16 * dp), pv = Math.round(10 * dp);
        setPadding(ph, pv, ph, pv);
        setBackgroundResource(R.drawable.pagine_row_background);
        boolean active = onClick != null || onStep != null;
        setFocusable(active);
        setClickable(onClick != null);
        if (onClick != null) setOnClickListener(v -> onClick.run());
        if (onStep != null) {
            setOnKeyListener((v, code, e) -> {
                if (code != KeyEvent.KEYCODE_DPAD_LEFT && code != KeyEvent.KEYCODE_DPAD_RIGHT) return false;
                if (e.getAction() == KeyEvent.ACTION_DOWN) onStep.step(code == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1);
                return true;
            });
        }

        LinearLayout text = new LinearLayout(context);
        text.setOrientation(VERTICAL);
        TextView label = new TextView(context);
        label.setText(name);
        label.setTextSize(16);
        label.setTextColor(Stile.TESTO);
        Stile.carattere(label, 500);
        text.addView(label);
        desc = new TextView(context);
        desc.setTextSize(12);
        desc.setTextColor(Stile.SPENTO);
        Stile.carattere(desc, 400);
        desc.setPadding(0, Math.round(2 * dp), Math.round(16 * dp), 0);
        text.addView(desc);
        setDetail(description);
        addView(text, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));

        if (bar) {
            // La barra della luminosità sotto il nome: il nome resta su una riga anche con le luci dai nomi lunghi.
            LinearLayout track = new LinearLayout(context);
            track.setOrientation(HORIZONTAL);
            track.setBackgroundColor(0x33FFFFFF);
            fill = new View(context);
            fill.setBackgroundColor(Stile.AMBRA);
            rest = new View(context);
            track.addView(fill, new LayoutParams(0, LayoutParams.MATCH_PARENT, 0f));
            track.addView(rest, new LayoutParams(0, LayoutParams.MATCH_PARENT, 1f));
            LayoutParams tp = new LayoutParams(Math.round(180 * dp), Math.round(4 * dp));
            tp.topMargin = Math.round(8 * dp);
            text.addView(track, tp);
        } else {
            fill = rest = null;
        }
        label.setSingleLine(true);
        label.setEllipsize(android.text.TextUtils.TruncateAt.END);

        value = new TextView(context);
        value.setTextSize(15);
        value.setTextColor(Stile.AMBRA);
        Stile.carattere(value, 600);
        value.setGravity(Gravity.END);
        value.setMinWidth(Math.round(90 * dp));
        addView(value, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
    }

    void setDetail(String d) {
        desc.setText(d == null ? "" : d);
        desc.setVisibility(d == null || d.isEmpty() ? GONE : VISIBLE);
    }

    void setValue(String v) {
        value.setText(v);
    }

    /** The slider's position, 0 to 1. */
    void setBar(float fraction) {
        if (fill == null) return;
        float f = Math.max(0f, Math.min(1f, fraction));
        ((LayoutParams) fill.getLayoutParams()).weight = f;
        ((LayoutParams) rest.getLayoutParams()).weight = 1f - f;
        fill.requestLayout();
    }
}
