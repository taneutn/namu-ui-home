package com.example.galaxyhome;

import android.content.Context;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.FrameLayout;

/** 위젯을 감싸, 위젯 안의 버튼 위에서도 길게 누르기를 알아챈다. */
final class WidgetFrame extends FrameLayout {
    private final int slop;
    private final Runnable onHold;
    private final Runnable check = this::hold;
    private float downX, downY;
    private boolean held;

    WidgetFrame(Context c, View content, Runnable onHold) {
        super(c);
        this.onHold = onHold;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        if (content.getParent() != null) ((ViewGroup) content.getParent()).removeView(content);
        int pad = Ui.dp(c, 5);
        setPadding(pad, pad, pad, pad);
        addView(content, new LayoutParams(-1, -1, android.view.Gravity.CENTER));
    }

    private void hold() {
        held = true;
        onHold.run();
    }

    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                held = false;
                downX = e.getX();
                downY = e.getY();
                removeCallbacks(check);
                postDelayed(check, ViewConfiguration.getLongPressTimeout());
                break;
            case MotionEvent.ACTION_MOVE:
                if (Math.hypot(e.getX() - downX, e.getY() - downY) > slop) removeCallbacks(check);
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(check);
                break;
            default:
        }
        super.dispatchTouchEvent(e);
        return true;
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent e) { return held; }

    @Override public boolean onTouchEvent(MotionEvent e) { return true; }

    /** 손가락 아래에 세로로 스크롤되는 목록이 있으면 앱스 화면을 열지 않는다. */
    boolean scrolls(float x, float y, boolean up) { return scrolls(this, x, y, up ? 1 : -1); }

    private static boolean scrolls(ViewGroup parent, float x, float y, int direction) {
        for (int i = 0; i < parent.getChildCount(); i++) {
            View v = parent.getChildAt(i);
            float cx = x - v.getLeft(), cy = y - v.getTop();
            if (v.getVisibility() != VISIBLE || cx < 0 || cy < 0 || cx >= v.getWidth() || cy >= v.getHeight()) continue;
            if (v.canScrollVertically(direction) || v instanceof ViewGroup && scrolls((ViewGroup) v, cx, cy, direction)) return true;
        }
        return false;
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(check);
        super.onDetachedFromWindow();
    }
}
