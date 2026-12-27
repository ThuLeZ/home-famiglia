package com.cosyhome.tv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.text.Layout;
import android.util.AttributeSet;
import android.widget.TextView;

/**
 * Text with a border: the letters' outline drawn first in one colour, then the letters filled in
 * another on top. Black letters edged in white read on any sky or photo, light or dark.
 *
 * <p>The border reaches half its width outside the letters. TextView clips its text to the space
 * inside its padding on the left and right, so the border is drawn here, straight from the text's
 * layout, and the view keeps that half width free as extra padding on every side: otherwise the
 * first and last letters lose the outer edge of their border.
 */
public class OutlinedTextView extends TextView {

    private int outline = 0xFFFFFFFF;
    /** The border's width as a share of the text size. */
    private float weight = 0.06f;
    /** The extra padding given to the border, so it can be taken back when the border changes. */
    private int extra;

    public OutlinedTextView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    void setOutline(int color, float shareOfTextSize) {
        outline = color;
        weight = shareOfTextSize;
        fitBorder();
        invalidate();
    }

    private boolean hasBorder() {
        return Color.alpha(outline) != 0 && weight > 0f;
    }

    private float strokeWidth() {
        return Math.max(2f * getResources().getDisplayMetrics().density, getTextSize() * weight);
    }

    /** Keeps half the border's width, plus a pixel, free around the text. */
    private void fitBorder() {
        int want = hasBorder() ? (int) Math.ceil(strokeWidth() / 2f) + 1 : 0;
        if (want == extra) return;
        int d = want - extra;
        extra = want;
        setPadding(getPaddingLeft() + d, getPaddingTop() + d, getPaddingRight() + d, getPaddingBottom() + d);
    }

    @Override
    public void setTextSize(int unit, float size) {
        super.setTextSize(unit, size);
        fitBorder();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        fitBorder();
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        Layout layout = getLayout();
        if (hasBorder() && layout != null) {
            Paint p = getPaint();
            int fill = p.getColor();
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setStrokeWidth(strokeWidth());
            p.setColor(outline);
            canvas.save();
            canvas.translate(getCompoundPaddingLeft(), getExtendedPaddingTop() + verticalOffset(layout));
            layout.draw(canvas);
            canvas.restore();
            p.setStyle(Paint.Style.FILL);
            p.setColor(fill);
        }
        super.onDraw(canvas);
    }

    /** Where TextView puts the text inside its box when the view is taller than the text. */
    private int verticalOffset(Layout layout) {
        int box = getMeasuredHeight() - getExtendedPaddingTop() - getExtendedPaddingBottom();
        int text = layout.getHeight();
        if (text >= box) return 0;
        int g = getGravity() & android.view.Gravity.VERTICAL_GRAVITY_MASK;
        if (g == android.view.Gravity.BOTTOM) return box - text;
        if (g == android.view.Gravity.CENTER_VERTICAL) return (box - text) / 2;
        return 0;
    }
}
