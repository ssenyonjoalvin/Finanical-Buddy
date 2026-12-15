package com.example.financebuddy.ui.common;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** A ring split into coloured shares, with two lines of text in the middle (e.g. "UGX 414,000" / "spent"). */
public class DonutView extends View {
    private long[] values = new long[0];
    private int[] colors = new int[0];
    private String center = "", caption = "";
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG), track = new Paint(Paint.ANTI_ALIAS_FLAG),
            big = new Paint(Paint.ANTI_ALIAS_FLAG), small = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;

    public DonutView(Context context, int trackColor, int textColor, int captionColor) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        ring.setStyle(Paint.Style.STROKE); ring.setStrokeWidth(18 * density); ring.setStrokeCap(Paint.Cap.BUTT);
        track.setStyle(Paint.Style.STROKE); track.setStrokeWidth(18 * density); track.setColor(trackColor);
        big.setColor(textColor); big.setTextAlign(Paint.Align.CENTER); big.setFakeBoldText(true); big.setTextSize(16 * density);
        small.setColor(captionColor); small.setTextAlign(Paint.Align.CENTER); small.setTextSize(12 * density);
        int size = Math.round(150 * density); setMinimumWidth(size); setMinimumHeight(size);
    }

    public void setShares(long[] values, int[] colors, String center, String caption, String description) {
        this.values = values.clone(); this.colors = colors.clone(); this.center = center; this.caption = caption;
        setContentDescription(description);
        invalidate();
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        setMeasuredDimension(resolveSize(getSuggestedMinimumWidth(), widthSpec), resolveSize(getSuggestedMinimumHeight(), heightSpec));
    }

    @Override protected void onDraw(Canvas canvas) {
        float stroke = ring.getStrokeWidth(), size = Math.min(getWidth(), getHeight()) - stroke;
        float left = (getWidth() - size) / 2, top = (getHeight() - size) / 2;
        RectF box = new RectF(left, top, left + size, top + size);
        canvas.drawArc(box, 0, 360, false, track);
        long total = 0;
        for (long v : values) total += Math.max(0, v);
        if (total > 0) {
            float angle = -90, gap = values.length > 1 ? 2 : 0;
            for (int i = 0; i < values.length; i++) {
                float sweep = 360f * Math.max(0, values[i]) / total;
                if (sweep <= 0) continue;
                ring.setColor(colors[i % colors.length]);
                canvas.drawArc(box, angle + gap / 2, Math.max(0.5f, sweep - gap), false, ring);
                angle += sweep;
            }
        }
        float cy = getHeight() / 2f;
        float fit = size - stroke * 2;
        while (big.measureText(center) > fit && big.getTextSize() > 9 * density) big.setTextSize(big.getTextSize() - density);
        canvas.drawText(center, getWidth() / 2f, cy, big);
        canvas.drawText(caption, getWidth() / 2f, cy + 16 * density, small);
    }
}
