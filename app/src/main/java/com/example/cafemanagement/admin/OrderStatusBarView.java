package com.example.cafemanagement.admin;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

/**
 * Horizontal segmented status bar for Order Status Distribution.
 */
public class OrderStatusBarView extends View {

    private int pending = 0;
    private int preparing = 0;
    private int ready = 0;
    private int completed = 0;
    private int cancelled = 0;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    public OrderStatusBarView(Context context) {
        super(context);
    }

    public OrderStatusBarView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
    }

    public OrderStatusBarView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    public void setCounts(int pending, int preparing, int ready, int completed, int cancelled) {
        this.pending = Math.max(0, pending);
        this.preparing = Math.max(0, preparing);
        this.ready = Math.max(0, ready);
        this.completed = Math.max(0, completed);
        this.cancelled = Math.max(0, cancelled);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float r = h / 2f;

        int total = pending + preparing + ready + completed + cancelled;
        if (total <= 0) {
            paint.setColor(Color.parseColor("#2E221D"));
            rect.set(0, 0, w, h);
            canvas.drawRoundRect(rect, r, r, paint);
            return;
        }

        int[] counts = {pending, preparing, ready, completed, cancelled};
        int[] colors = {
                Color.parseColor("#D97724"), // Pending - Warm Amber
                Color.parseColor("#C88A4B"), // Preparing - Crema
                Color.parseColor("#4E8D6A"), // Ready - Matcha
                Color.parseColor("#4E8D6A"), // Completed - Matcha
                Color.parseColor("#C94A4A")  // Cancelled - Crimson
        };

        float d = getResources().getDisplayMetrics().density;
        float gap = 2f * d;
        float curX = 0;

        for (int i = 0; i < counts.length; i++) {
            if (counts[i] <= 0) continue;
            float segW = (counts[i] / (float) total) * w;
            float right = Math.min(w, curX + Math.max(segW - gap, 4f * d));
            paint.setColor(colors[i]);
            rect.set(curX, 0, right, h);
            canvas.drawRoundRect(rect, r, r, paint);
            curX += segW;
        }
    }
}
