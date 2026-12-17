package com.example.galaxyhome;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/** 위젯 둘레의 테두리. 모서리나 변을 끌면 칸 단위로 크기가 바뀐다. */
final class ResizeOverlay extends View {
    interface Host {
        /** 새 칸 크기를 적용하고, 실제로 차지한 화면 위치를 돌려준다. */
        Rect resize(int left, int top, int right, int bottom);
        void done();
        void touched();
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box;
    private final Host host;
    private final int cellWidth, cellHeight;
    private Rect actual;
    private boolean left, top, right, bottom;
    private float startX, startY;
    private RectF from;

    ResizeOverlay(Context c, Rect bounds, int cellWidth, int cellHeight, Host host) {
        super(c);
        this.host = host;
        this.cellWidth = cellWidth;
        this.cellHeight = cellHeight;
        actual = bounds;
        box = new RectF(bounds);
        setAlpha(0f);
        animate().alpha(1f).setDuration(Ui.FAST).setInterpolator(Ui.EASE).start();
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX(), y = e.getY(), reach = Ui.dp(getContext(), 26);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                boolean near = x > box.left - reach && x < box.right + reach && y > box.top - reach && y < box.bottom + reach;
                left = near && Math.abs(x - box.left) < reach;
                right = near && !left && Math.abs(x - box.right) < reach;
                top = near && Math.abs(y - box.top) < reach;
                bottom = near && !top && Math.abs(y - box.bottom) < reach;
                if (!left && !right && !top && !bottom) {
                    host.done();
                    return true;
                }
                host.touched();
                startX = x;
                startY = y;
                from = new RectF(box);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (from == null) return true;
                float dx = x - startX, dy = y - startY;
                if (left) box.left = Math.min(from.left + dx, from.right - cellWidth * 0.8f);
                if (right) box.right = Math.max(from.right + dx, from.left + cellWidth * 0.8f);
                if (top) box.top = Math.min(from.top + dy, from.bottom - cellHeight * 0.8f);
                if (bottom) box.bottom = Math.max(from.bottom + dy, from.top + cellHeight * 0.8f);
                int l = Math.round((box.left - actual.left) / cellWidth), r = Math.round((box.right - actual.right) / cellWidth);
                int t = Math.round((box.top - actual.top) / cellHeight), b = Math.round((box.bottom - actual.bottom) / cellHeight);
                if (l != 0 || r != 0 || t != 0 || b != 0) actual = host.resize(l, t, r, b);
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                from = null;
                box.set(actual);
                invalidate();
                return true;
            default:
                return true;
        }
    }

    @Override protected void onDraw(Canvas c) {
        float r = Ui.dp(getContext(), 16), arm = Ui.dp(getContext(), 12);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(Ui.dp(getContext(), 1.8f));
        paint.setColor(0x99FFFFFF);
        c.drawRoundRect(box, r, r, paint);
        paint.setStrokeWidth(Ui.dp(getContext(), 4.5f));
        paint.setColor(0xFFFFFFFF);
        for (int i = 0; i < 4; i++) {
            boolean isLeft = i % 2 == 0, isTop = i < 2;
            float x = isLeft ? box.left : box.right, y = isTop ? box.top : box.bottom, sx = isLeft ? 1 : -1, sy = isTop ? 1 : -1;
            c.drawLine(x + sx * r, y, x + sx * (r + arm), y, paint);
            c.drawLine(x, y + sy * r, x, y + sy * (r + arm), paint);
            float ox = isLeft ? x : x - 2 * r, oy = isTop ? y : y - 2 * r;
            c.drawArc(ox, oy, ox + 2 * r, oy + 2 * r, isTop ? (isLeft ? 180 : 270) : (isLeft ? 90 : 0), 90, false, paint);
        }
    }
}
