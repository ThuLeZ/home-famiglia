package com.cosyhome.tv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.text.Layout;
import android.util.AttributeSet;
import android.view.Gravity;
import android.widget.TextView;

/**
 * Text with a border: the letters' outline drawn first in one colour, then the letters filled in
 * another on top. Black letters edged in white read on any sky or photo, light or dark.
 *
 * <p>The border reaches half its width outside the letters. TextView clips its text to the space
 * inside its padding on the left and right, and on the TVs (Android 11) its drawing kept cutting the
 * border there even with room around it. So with a border the letters are not drawn by TextView at
 * all: border and fill are drawn here as shapes, from one outline of the text, and the view keeps
 * half the border's width free as extra padding on every side.
 */
public class OutlinedTextView extends TextView {

    private int outline = 0xFFFFFFFF;
    /** The border's width as a share of the text size. */
    private float weight = 0.06f;
    /** The extra padding given to the border, so it can be taken back when the border changes. */
    private int extra;
    /** A copy of the text paint: TextView's own paint is never changed here. */
    private final Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path letters = new Path();
    private final Path line = new Path();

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
        if (!hasBorder() || layout == null) {
            super.onDraw(canvas);
            return;
        }
        brush.set(getPaint());
        CharSequence text = layout.getText();
        letters.reset();
        for (int i = 0; i < layout.getLineCount(); i++) {
            String s = text.subSequence(layout.getLineStart(i), layout.getLineEnd(i)).toString();
            brush.getTextPath(s, 0, s.length(), layout.getLineLeft(i), layout.getLineBaseline(i), line);
            letters.addPath(line);
        }
        canvas.save();
        canvas.translate(getCompoundPaddingLeft(), getExtendedPaddingTop() + verticalOffset(layout));
        brush.setStyle(Paint.Style.STROKE);
        brush.setStrokeJoin(Paint.Join.ROUND);
        brush.setStrokeWidth(strokeWidth());
        brush.setColor(outline);
        canvas.drawPath(letters, brush);
        brush.setStyle(Paint.Style.FILL);
        brush.setColor(getCurrentTextColor());
        canvas.drawPath(letters, brush);
        canvas.restore();
    }

    /** Where TextView puts the text inside its box when the view is taller than the text. */
    private int verticalOffset(Layout layout) {
        int box = getMeasuredHeight() - getExtendedPaddingTop() - getExtendedPaddingBottom();
        int text = layout.getHeight();
        if (text >= box) return 0;
        int g = getGravity() & Gravity.VERTICAL_GRAVITY_MASK;
        if (g == Gravity.BOTTOM) return box - text;
        if (g == Gravity.CENTER_VERTICAL) return (box - text) / 2;
        return 0;
    }
}
