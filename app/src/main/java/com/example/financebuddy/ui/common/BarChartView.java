package com.example.financebuddy.ui.common;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A simple bar chart drawn on a Canvas (no chart library): one bar per bucket, labels underneath, the
 * highlighted bar's value in a tag above it. The whole chart is described in its content description
 * for screen readers.
 */
public class BarChartView extends View {
    public static final class Bar {
        public final String label, valueText; public final long value;
        public Bar(String label, long value, String valueText) { this.label = label; this.value = value; this.valueText = valueText; }
    }
    private List<Bar> bars = Collections.emptyList();
    private int highlight = -1;
    private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG), track = new Paint(Paint.ANTI_ALIAS_FLAG),
            label = new Paint(Paint.ANTI_ALIAS_FLAG), tag = new Paint(Paint.ANTI_ALIAS_FLAG), tagText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;

    public BarChartView(Context context, int barColor, int trackColor, int labelColor, int tagTextColor) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        bar.setColor(barColor); track.setColor(trackColor); tag.setColor(barColor);
        label.setColor(labelColor); label.setTextSize(11 * density); label.setTextAlign(Paint.Align.CENTER);
        tagText.setColor(tagTextColor); tagText.setTextSize(11 * density); tagText.setTextAlign(Paint.Align.CENTER); tagText.setFakeBoldText(true);
        setMinimumHeight(Math.round(180 * density));
    }

    /** @param highlight index of the bar to tag with its value (usually the current period), or -1 */
    public void setBars(List<Bar> bars, int highlight, String description) {
        this.bars = new ArrayList<>(bars); this.highlight = highlight;
        setContentDescription(description);
        invalidate();
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        setMeasuredDimension(getDefaultSize(getSuggestedMinimumWidth(), widthSpec), resolveSize(getSuggestedMinimumHeight(), heightSpec));
    }

    @Override protected void onDraw(Canvas canvas) {
        if (bars.isEmpty()) return;
        long max = 1;
        for (Bar b : bars) max = Math.max(max, b.value);
        float labelBand = 22 * density, tagBand = 30 * density;
        float top = getPaddingTop() + tagBand, bottom = getHeight() - getPaddingBottom() - labelBand;
        float slot = (getWidth() - getPaddingLeft() - getPaddingRight()) / (float) bars.size();
        float width = Math.min(slot * 0.5f, 22 * density), radius = width / 2;
        for (int i = 0; i < bars.size(); i++) {
            Bar b = bars.get(i);
            float cx = getPaddingLeft() + slot * i + slot / 2;
            if (b.value <= 0) canvas.drawRoundRect(new RectF(cx - width / 2, bottom - 4 * density, cx + width / 2, bottom), 2 * density, 2 * density, track);   // nothing spent: a stub, so it can't read as a full bar
            float h = (bottom - top) * (b.value / (float) max);
            if (b.value > 0) canvas.drawRoundRect(new RectF(cx - width / 2, Math.min(bottom - h, bottom - width), cx + width / 2, bottom), radius, radius, bar);
            canvas.drawText(b.label, cx, bottom + labelBand - 6 * density, label);
            if (i == highlight && b.value > 0) {
                float tw = tagText.measureText(b.valueText) + 12 * density, ty = Math.max(getPaddingTop(), bottom - h - tagBand + 2 * density);
                float left = Math.max(0, Math.min(getWidth() - tw, cx - tw / 2));
                canvas.drawRoundRect(new RectF(left, ty, left + tw, ty + 22 * density), 8 * density, 8 * density, tag);
                canvas.drawText(b.valueText, left + tw / 2, ty + 15 * density, tagText);
            }
        }
    }
}
