package com.example.galaxyhome;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** 페이지 표시 점. */
final class PageDots extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int count;
    private float position;
    private int color = 0xFFFFFFFF;

    PageDots(Context c) { super(c); }

    private int house = -1;
    private boolean plus;
    private final android.graphics.Path path = new android.graphics.Path();

    /** 편집 모드에서 기본 페이지는 집 모양, 맨 끝은 더하기 모양으로 그린다. */
    void editing(int main, boolean on) {
        house = on ? main : -1;
        plus = on;
        invalidate();
    }

    void color(int c) { color = c; invalidate(); }
    void count(int c) { count = c; invalidate(); }
    void position(float p) { position = p; invalidate(); }

    @Override protected void onDraw(Canvas canvas) {
        if (count < 2) return;
        float r = Ui.dp(getContext(), 3.2f), gap = Math.min(r * 5, getWidth() / (float) count);
        float x = (getWidth() - gap * (count - 1)) / 2f, cy = getHeight() / 2f;
        for (int i = 0; i < count; i++) {
            float d = Math.abs(position - i);
            float on = Math.max(0, 1 - Math.min(d, count - d)); // 마지막과 첫 페이지도 이어진다
            paint.setColor(color);
            paint.setAlpha((int) (125 + 130 * on));
            float cx = x + gap * i;
            if (i == house) {
                float s = r * 1.7f;
                path.reset();
                path.moveTo(cx, cy - s);
                path.lineTo(cx + s, cy - s * 0.15f);
                path.lineTo(cx + s, cy + s);
                path.lineTo(cx - s, cy + s);
                path.lineTo(cx - s, cy - s * 0.15f);
                path.close();
                canvas.drawPath(path, paint);
            } else if (plus && i == count - 1) {
                float s = r * 1.5f, t = r * 0.4f;
                canvas.drawRect(cx - s, cy - t, cx + s, cy + t, paint);
                canvas.drawRect(cx - t, cy - s, cx + t, cy + s, paint);
            } else canvas.drawCircle(cx, cy, r * (0.88f + 0.12f * on), paint);
        }
    }
}
