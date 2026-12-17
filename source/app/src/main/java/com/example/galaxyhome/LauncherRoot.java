package com.example.galaxyhome;

import android.content.Context;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;

/** 손가락을 따라 앱스 화면을 열고 닫는 최상위 레이아웃. */
final class LauncherRoot extends FrameLayout {
    interface Host {
        boolean canDrag(boolean up);
        /** 아래로 쓸어내림. 처리했으면 true. */
        boolean pulledDown();
        void dragStart();
        void drag(float dy);
        void dragEnd(float velocityY);
        void longPress(float x, float y);
        void itemDragStart(float x, float y);
        void itemDrag(float x, float y);
        void itemDrop(boolean cancelled);
    }

    private final Host host;
    private final int slop;
    private final GestureDetector longPress;
    private VelocityTracker velocity;
    private float downX, downY, startY;
    private boolean dragging, rejected, armed, itemDragging, swallowed;
    private float lastX, lastY, armX, armY;

    LauncherRoot(Context c, Host host) {
        super(c);
        this.host = host;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        longPress = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override public void onLongPress(MotionEvent e) {
                if (!dragging) host.longPress(e.getX(), e.getY());
            }
        });
        setMotionEventSplittingEnabled(false);
    }

    float lastX() { return lastX; }
    float lastY() { return lastY; }
    float downX() { return downX; }
    float downY() { return downY; }

    /** 앱을 길게 눌렀을 때 부른다. 이어서 손가락을 움직이면 앱을 끌기 시작한다. */
    void armItemDrag() {
        armed = true;
        armX = lastX;
        armY = lastY;
    }

    private boolean handleItemDrag(MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) armed = itemDragging = false;
        if (!armed && !itemDragging) return false;
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            boolean was = itemDragging;
            armed = itemDragging = false;
            if (was) host.itemDrop(action == MotionEvent.ACTION_CANCEL);
            return was;
        }
        if (action != MotionEvent.ACTION_MOVE) return true;
        if (!itemDragging) {
            if (Math.hypot(lastX - armX, lastY - armY) < slop) return true;
            itemDragging = true;
            MotionEvent cancel = MotionEvent.obtain(e);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            super.dispatchTouchEvent(cancel);
            cancel.recycle();
            host.itemDragStart(lastX, lastY);
        }
        host.itemDrag(lastX, lastY);
        return true;
    }

    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        lastX = e.getX();
        lastY = e.getY();
        if (handleItemDrag(e)) return true;
        longPress.onTouchEvent(e);
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            if (velocity != null) velocity.recycle();
            velocity = VelocityTracker.obtain();
            downX = e.getX();
            downY = e.getY();
            dragging = rejected = swallowed = false;
        }
        if (velocity != null) velocity.addMovement(e);
        boolean handled = super.dispatchTouchEvent(e);
        int action = e.getActionMasked();
        if ((action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) && velocity != null) {
            velocity.recycle();
            velocity = null;
        }
        return handled;
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent e) {
        return e.getActionMasked() == MotionEvent.ACTION_MOVE && maybeStart(e);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_MOVE:
                if (swallowed) break;
                if ((dragging || maybeStart(e)) && !swallowed) host.drag(e.getY() - startY);
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (dragging) {
                    float v = 0;
                    if (velocity != null && e.getActionMasked() == MotionEvent.ACTION_UP) {
                        velocity.computeCurrentVelocity(1000);
                        v = velocity.getYVelocity();
                    }
                    dragging = false;
                    host.dragEnd(v);
                }
                break;
            default:
        }
        return true;
    }

    private boolean maybeStart(MotionEvent e) {
        if (dragging || swallowed) return true;
        if (rejected) return false;
        float dx = e.getX() - downX, dy = e.getY() - downY;
        if (Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy)) {
            rejected = true; // 좌우 페이지 넘기기
            return false;
        }
        if (Math.abs(dy) <= slop || Math.abs(dy) < Math.abs(dx) * 1.2f) return false;
        if (dy > slop * 2 && host.pulledDown()) {
            swallowed = true;
            return true;
        }
        if (!host.canDrag(dy < 0)) return false;
        dragging = true;
        startY = e.getY();
        host.dragStart();
        return true;
    }
}
