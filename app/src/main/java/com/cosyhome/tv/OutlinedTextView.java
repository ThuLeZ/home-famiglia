package com.cosyhome.tv;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.widget.TextView;

/**
 * Text with a border: the letters' outline drawn first in one colour, then the letters filled in
 * another on top. Black letters edged in white read on any sky or photo, light or dark.
 */
public class OutlinedTextView extends TextView {

    private int outline = 0xFFFFFFFF;
    /** The border's width as a share of the text size. */
    private float weight = 0.06f;
    private boolean drawing;

    public OutlinedTextView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    void setOutline(int color, float shareOfTextSize) {
        outline = color;
        weight = shareOfTextSize;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        ColorStateList fill = getTextColors();
        Paint p = getPaint();
        drawing = true;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeWidth(Math.max(2f * getResources().getDisplayMetrics().density, getTextSize() * weight));
        setTextColor(outline);
        super.onDraw(canvas);
        p.setStyle(Paint.Style.FILL);
        setTextColor(fill);
        super.onDraw(canvas);
        drawing = false;
    }

    /** The colour swaps in {@link #onDraw} must not ask for another frame. */
    @Override
    public void invalidate() {
        if (!drawing) super.invalidate();
    }
}
