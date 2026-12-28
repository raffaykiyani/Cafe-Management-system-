package com.example.cafemanagement.admin;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextPaint;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Dark-glass rounded vertical bar chart with floating pill tooltip on the active bar
 * for the Revenue Forecast card.
 */
public class ForecastBarChartView extends View {

    private final List<String> labels = new ArrayList<>();
    private final List<Double> values = new ArrayList<>();
    private final List<RectF> barRects = new ArrayList<>();
    private int selectedIndex = -1;

    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint activeBarPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tooltipBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint labelPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint tooltipTextPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);

    public ForecastBarChartView(Context context) {
        super(context);
        init();
    }

    public ForecastBarChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        float d = getResources().getDisplayMetrics().density;
        barPaint.setColor(Color.parseColor("#2E221D"));
        activeBarPaint.setColor(Color.parseColor("#C88A4B"));
        tooltipBgPaint.setColor(Color.parseColor("#C88A4B"));

        labelPaint.setColor(Color.parseColor("#9E8E82"));
        labelPaint.setTextSize(9.5f * d);
        labelPaint.setTextAlign(Paint.Align.CENTER);

        tooltipTextPaint.setColor(Color.parseColor("#140D0A"));
        tooltipTextPaint.setTextSize(10f * d);
        tooltipTextPaint.setFakeBoldText(true);
        tooltipTextPaint.setTextAlign(Paint.Align.CENTER);
        tooltipTextPaint.setFontFeatureSettings("tnum");
    }

    public void setData(List<String> newLabels, List<Double> newValues) {
        labels.clear();
        values.clear();
        if (newLabels != null && newValues != null) {
            int n = Math.min(newLabels.size(), newValues.size());
            for (int i = 0; i < n; i++) {
                labels.add(newLabels.get(i));
                values.add(newValues.get(i));
            }
        }
        if (values.isEmpty()) {
            selectedIndex = -1;
        } else {
            // Highlight highest value bar by default
            int best = 0;
            for (int i = 1; i < values.size(); i++) {
                if (values.get(i) >= values.get(best)) best = i;
            }
            selectedIndex = best;
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        barRects.clear();
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0 || values.isEmpty()) return;

        float d = getResources().getDisplayMetrics().density;
        float topSpace = 28f * d;
        float bottomSpace = 20f * d;
        float chartH = Math.max(20f * d, h - topSpace - bottomSpace);

        double maxVal = 1.0;
        for (double v : values) {
            if (v > maxVal) maxVal = v;
        }

        int n = values.size();
        float slotW = w / (float) n;
        float barW = Math.min(20f * d, slotW * 0.55f);

        for (int i = 0; i < n; i++) {
            float cx = slotW * i + slotW / 2f;
            float ratio = (float) (values.get(i) / maxVal);
            float barH = Math.max(6f * d, chartH * ratio);
            float top = topSpace + (chartH - barH);
            float bottom = topSpace + chartH;

            RectF r = new RectF(cx - barW / 2f, top, cx + barW / 2f, bottom);
            barRects.add(r);

            boolean isSelected = (i == selectedIndex);
            canvas.drawRoundRect(r, 7f * d, 7f * d, isSelected ? activeBarPaint : barPaint);

            String lbl = i < labels.size() ? labels.get(i) : "";
            if (lbl.length() > 4) lbl = lbl.substring(0, 4);
            labelPaint.setColor(Color.parseColor(isSelected ? "#E8DFD5" : "#9E8E82"));
            canvas.drawText(lbl, cx, h - 4f * d, labelPaint);

            if (isSelected) {
                String tip = String.format(Locale.US, "Rs.%.0f", values.get(i));
                float tw = tooltipTextPaint.measureText(tip) + 14f * d;
                float th = 19f * d;
                float tipCx = Math.max(tw / 2f + 2f * d, Math.min(w - tw / 2f - 2f * d, cx));
                float tipTop = Math.max(2f * d, top - th - 5f * d);
                RectF tipRect = new RectF(tipCx - tw / 2f, tipTop, tipCx + tw / 2f, tipTop + th);
                canvas.drawRoundRect(tipRect, 10f * d, 10f * d, tooltipBgPaint);
                canvas.drawText(tip, tipCx, tipTop + 13f * d, tooltipTextPaint);
            }
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_UP && !barRects.isEmpty()) {
            float x = event.getX();
            for (int i = 0; i < barRects.size(); i++) {
                RectF r = barRects.get(i);
                if (x >= r.left - 12f && x <= r.right + 12f) {
                    selectedIndex = i;
                    invalidate();
                    return true;
                }
            }
        }
        return true;
    }

    @Override
    protected void onDetachedFromWindow() {
        barRects.clear();
        super.onDetachedFromWindow();
    }
}
