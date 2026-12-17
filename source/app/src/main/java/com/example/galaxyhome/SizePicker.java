package com.example.galaxyhome;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;

/** 앱 크기를 미리 보면서 세 단계로 고른다. */
final class SizePicker extends LinearLayout {
    private final Preview preview;

    SizePicker(Context c, int step, GlassMenu.Choice choice) {
        super(c);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        preview = new Preview(c, step);
        addView(preview, new LayoutParams(-1, Ui.dp(c, 190)));
        android.widget.TextView title = Ui.text(c, c.getString(R.string.app_size), 17, c.getColor(R.color.text));
        title.setPadding(Ui.dp(c, 22), Ui.dp(c, 4), Ui.dp(c, 22), 0);
        addView(title, new LayoutParams(-1, -2));
        LayoutParams lp = new LayoutParams(-1, Ui.dp(c, 68));
        lp.leftMargin = lp.rightMargin = Ui.dp(c, 22);
        addView(new Slider(c, step, v -> {
            preview.to(v);
            choice.set(v);
        }), lp);
    }

    private static final class Preview extends View {
        private static final int[] COLORS = {0xFF3D7BF5, 0xFFF2A93B, 0xFF22B573, 0xFF6A5AE0};
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float at;

        Preview(Context c, int step) {
            super(c);
            at = step;
        }

        void to(int step) {
            android.animation.ValueAnimator a = android.animation.ValueAnimator.ofFloat(at, step);
            a.setDuration(Ui.BASE);
            a.setInterpolator(Ui.EASE);
            a.addUpdateListener(v -> {
                at = (float) v.getAnimatedValue();
                invalidate();
            });
            a.start();
        }

        @Override protected void onDraw(Canvas c) {
            float u = Ui.dp(getContext(), 1), scale = 1 + at * 0.125f, icon = 46 * u * scale, cell = 68 * u, left = (getWidth() - cell * 4) / 2, top = 28 * u;
            paint.setColor(0xFF2B4C8C);
            c.drawRoundRect(left + 4 * u, top, left + cell * 2 - 8 * u, top + 136 * u, 24 * u, 24 * u, paint);
            paint.setColor(0xFFFFD45C);
            c.drawCircle(left + cell * 1.45f, top + 36 * u, 16 * u, paint);
            paint.setColor(0x66FFFFFF);
            for (int i = 0; i < 3; i++) c.drawRoundRect(left + 20 * u, top + (74 + i * 17) * u, left + (i == 0 ? 70 : 108) * u, top + (84 + i * 17) * u, 4 * u, 4 * u, paint);
            for (int i = 0; i < 4; i++) {
                float cx = left + cell * (2.5f + i % 2), cy = top + 28 * u + 72 * u * (i / 2);
                paint.setColor(COLORS[i]);
                c.drawRoundRect(cx - icon / 2, cy - icon / 2, cx + icon / 2, cy + icon / 2, icon * 0.36f, icon * 0.36f, paint);
                paint.setColor(0xFFFFFFFF);
                c.drawCircle(cx, cy, icon * 0.2f, paint);
                paint.setColor(getContext().getColor(R.color.track_off));
                c.drawRoundRect(cx - 16 * u, cy + 31 * u, cx + 16 * u, cy + 37 * u, 3 * u, 3 * u, paint);
            }
        }
    }

    private static final class Slider extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final GlassMenu.Choice choice;
        private int step;

        Slider(Context c, int step, GlassMenu.Choice choice) {
            super(c);
            this.step = step;
            this.choice = choice;
            describe();
        }

        private void describe() { setContentDescription(getContext().getString(R.string.app_size_step, step + 1)); }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) getParent().requestDisallowInterceptTouchEvent(true);
            float r = Ui.dp(getContext(), 13);
            int next = Math.max(0, Math.min(2, Math.round((e.getX() - r) / (getWidth() - 2 * r) * 2)));
            if (next != step) {
                step = next;
                describe();
                invalidate();
                choice.set(step);
            }
            return true;
        }

        @Override protected void onDraw(Canvas c) {
            float r = Ui.dp(getContext(), 13), cy = getHeight() / 2f, h = Ui.dp(getContext(), 7), w = getWidth() - 2 * r;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(getContext().getColor(R.color.divider));
            c.drawRoundRect(r - h, cy - h, getWidth() - r + h, cy + h, h, h, paint);
            paint.setColor(getContext().getColor(R.color.track_off));
            for (int i = 0; i < 3; i++) c.drawCircle(r + w * i / 2, cy, Ui.dp(getContext(), 3.5f), paint);
            float x = r + w * step / 2;
            paint.setColor(getContext().getColor(R.color.card));
            c.drawCircle(x, cy, r - 2, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Ui.dp(getContext(), 3));
            paint.setColor(getContext().getColor(R.color.accent));
            c.drawCircle(x, cy, r - Ui.dp(getContext(), 2), paint);
        }
    }
}
