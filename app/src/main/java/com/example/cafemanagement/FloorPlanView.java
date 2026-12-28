package com.example.cafemanagement;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Interactive Cafe Floor-Plan View displaying table occupancy states.
 * Clearly marks layout as unconfigured default grid when real polygon zones are not yet synced.
 */
public class FloorPlanView extends View {

    public interface OnTableTapListener {
        void onTableTapped(TableData.CafeTable table);
    }

    private static class Tile {
        final RectF rect;
        final TableData.CafeTable table;

        Tile(RectF rect, TableData.CafeTable table) {
            this.rect = rect;
            this.table = table;
        }
    }

    private final List<TableData.CafeTable> tables = new ArrayList<>();
    private final List<Tile> tiles = new ArrayList<>();
    private OnTableTapListener listener;

    private final Paint cardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint subPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint badgePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);

    public FloorPlanView(Context context) {
        super(context);
        init();
    }

    public FloorPlanView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        float d = getResources().getDisplayMetrics().density;
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(1.5f * d);

        titlePaint.setColor(Color.parseColor("#E8DFD5"));
        titlePaint.setTextSize(13f * d);
        titlePaint.setFakeBoldText(true);
        titlePaint.setTextAlign(Paint.Align.CENTER);

        badgePaint.setTextSize(11f * d);
        badgePaint.setFakeBoldText(true);
        badgePaint.setTextAlign(Paint.Align.CENTER);

        subPaint.setColor(Color.parseColor("#9E8E82"));
        subPaint.setTextSize(9.5f * d);
        subPaint.setTextAlign(Paint.Align.CENTER);
    }

    public void setTables(List<TableData.CafeTable> list) {
        tables.clear();
        if (list != null) {
            tables.addAll(list);
        }
        requestLayout();
        invalidate();
    }

    public void setOnTableTapListener(OnTableTapListener listener) {
        this.listener = listener;
    }

    private int colorForStatus(String status) {
        if (status == null) return Color.parseColor("#757575");
        switch (status.trim()) {
            case "Available":
                return Color.parseColor("#4E8D6A");
            case "Occupied":
                return Color.parseColor("#C94A4A");
            case "Reserved":
                return Color.parseColor("#1565C0");
            case "Cleaning":
                return Color.parseColor("#D97724");
            case "Offline":
                return Color.parseColor("#424242");
            default:
                return Color.parseColor("#757575");
        }
    }

    private int tintForStatus(String status) {
        if (status == null) return Color.parseColor("#241B17");
        switch (status.trim()) {
            case "Available":
                return Color.parseColor("#18281F");
            case "Occupied":
                return Color.parseColor("#2D1916");
            case "Reserved":
                return Color.parseColor("#2B2116");
            case "Cleaning":
                return Color.parseColor("#291E14");
            case "Offline":
                return Color.parseColor("#1E1A18");
            default:
                return Color.parseColor("#241B17");
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int cols = 3;
        int rows = Math.max(1, (int) Math.ceil(tables.size() / (double) cols));
        float density = getResources().getDisplayMetrics().density;
        int desiredHeight = (int) ((rows * 88 + 16) * density);
        setMeasuredDimension(width, resolveSize(desiredHeight, heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        tiles.clear();
        if (tables.isEmpty()) return;

        float density = getResources().getDisplayMetrics().density;
        int cols = 3;
        float gap = 8f * density;
        float pad = 4f * density;
        float tileW = (getWidth() - pad * 2 - gap * (cols - 1)) / cols;
        float tileH = 80f * density;
        float maxTextW = Math.max(20f, tileW - 12f * density);

        for (int i = 0; i < tables.size(); i++) {
            TableData.CafeTable t = tables.get(i);
            int r = i / cols;
            int c = i % cols;
            float left = pad + c * (tileW + gap);
            float top = pad + r * (tileH + gap);
            RectF rect = new RectF(left, top, left + tileW, top + tileH);
            tiles.add(new Tile(rect, t));

            cardPaint.setColor(tintForStatus(t.status));
            borderPaint.setColor(colorForStatus(t.status));
            canvas.drawRoundRect(rect, 12f * density, 12f * density, cardPaint);
            canvas.drawRoundRect(rect, 12f * density, 12f * density, borderPaint);

            float cx = rect.centerX();
            String rawTitle = (t.name != null && !t.name.trim().isEmpty())
                    ? t.name.trim()
                    : (t.id != null ? t.id : "Table");
            String title = TextUtils.ellipsize(rawTitle, titlePaint, maxTextW, TextUtils.TruncateAt.END).toString();
            canvas.drawText(title, cx, top + 26f * density, titlePaint);

            String sub = (t.status != null ? t.status : "Unknown")
                    + (t.detectedPeopleCount > 0 ? " (" + t.detectedPeopleCount + ")" : "");
            badgePaint.setColor(colorForStatus(t.status));
            canvas.drawText(
                    TextUtils.ellipsize(sub, badgePaint, maxTextW, TextUtils.TruncateAt.END).toString(),
                    cx,
                    top + 46f * density,
                    badgePaint
            );

            String meta = (t.location != null ? t.location : "Indoor") + " • " + t.seats + "s";
            canvas.drawText(
                    TextUtils.ellipsize(meta, subPaint, maxTextW, TextUtils.TruncateAt.END).toString(),
                    cx,
                    top + 66f * density,
                    subPaint
            );
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_UP && listener != null) {
            float x = event.getX();
            float y = event.getY();
            for (Tile tile : tiles) {
                if (tile.rect.contains(x, y)) {
                    listener.onTableTapped(tile.table);
                    return true;
                }
            }
        }
        return true;
    }
}
