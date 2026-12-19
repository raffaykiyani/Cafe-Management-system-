package com.example.cafemanagement.admin;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Lightweight, theme-matched Canvas bar chart for Administrator revenue analytics.
 */
public class RevenueBarChartView extends View {

    private final List<String> labels = new ArrayList<>();
    private final List<Double> values = new ArrayList<>();

    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barHighlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint valuePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF barRect = new RectF();

    public RevenueBarChartView(Context context) {
        super(context);
        init(context);
    }

    public RevenueBarChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public RevenueBarChartView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        float density = context.getResources().getDisplayMetrics().density;

        barPaint.setColor(Color.parseColor("#A66B35"));
        barPaint.setStyle(Paint.Style.FILL);

        barHighlightPaint.setColor(Color.parseColor("#35180D"));
        barHighlightPaint.setStyle(Paint.Style.FILL);

        gridPaint.setColor(Color.parseColor("#E9CBAA"));
        gridPaint.setStrokeWidth(1f * density);

        labelPaint.setColor(Color.parseColor("#806B5B"));
        labelPaint.setTextSize(10.5f * density);
        labelPaint.setTextAlign(Paint.Align.CENTER);

        valuePaint.setColor(Color.parseColor("#35180D"));
        valuePaint.setTextSize(9.5f * density);
        valuePaint.setTextAlign(Paint.Align.CENTER);
    }

    public void setData(List<String> newLabels, List<Double> newValues) {
        labels.clear();
        values.clear();
        if (newLabels != null) labels.addAll(newLabels);
        if (newValues != null) values.addAll(newValues);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        int count = Math.min(labels.size(), values.size());
        if (count == 0) {
            canvas.drawText("No revenue data yet", getWidth() / 2f, getHeight() / 2f, labelPaint);
            return;
        }

        float density = getResources().getDisplayMetrics().density;
        float topPad = 22f * density;
        float bottomPad = 24f * density;
        float sidePad = 8f * density;
        float chartHeight = Math.max(1f, getHeight() - topPad - bottomPad);
        float chartWidth = Math.max(1f, getWidth() - (2 * sidePad));

        double maxVal = 0;
        int maxIdx = 0;
        for (int i = 0; i < count; i++) {
            if (values.get(i) > maxVal) {
                maxVal = values.get(i);
                maxIdx = i;
            }
        }
        if (maxVal <= 0) maxVal = 1.0;

        // Horizontal baseline + mid gridline
        float baseY = topPad + chartHeight;
        canvas.drawLine(sidePad, baseY, getWidth() - sidePad, baseY, gridPaint);
        canvas.drawLine(sidePad, topPad + chartHeight * 0.5f, getWidth() - sidePad, topPad + chartHeight * 0.5f, gridPaint);

        float slotWidth = chartWidth / count;
        float barWidth = Math.min(28f * density, slotWidth * 0.55f);
        float radius = 6f * density;

        for (int i = 0; i < count; i++) {
            double val = Math.max(0, values.get(i));
            float ratio = (float) (val / maxVal);
            float barH = Math.max(val > 0 ? 4f * density : 2f * density, ratio * chartHeight);
            float cx = sidePad + slotWidth * i + slotWidth / 2f;
            float left = cx - barWidth / 2f;
            float right = cx + barWidth / 2f;
            float top = baseY - barH;

            barRect.set(left, top, right, baseY);
            Paint p = (i == maxIdx && val > 0) ? barHighlightPaint : barPaint;
            canvas.drawRoundRect(barRect, radius, radius, p);

            if (val > 0) {
                String valText = val >= 1000
                        ? String.format(Locale.US, "%.1fk", val / 1000.0)
                        : String.format(Locale.US, "%.0f", val);
                canvas.drawText(valText, cx, top - (4f * density), valuePaint);
            }

            canvas.drawText(labels.get(i), cx, baseY + (15f * density), labelPaint);
        }
    }
}
