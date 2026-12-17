package com.example.galaxyhome;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.annotation.TargetApi;
import android.graphics.Insets;
import android.os.Build;
import android.os.CancellationSignal;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsAnimationControlListener;
import android.view.WindowInsetsAnimationController;
import android.view.WindowInsetsController;
import android.view.inputmethod.InputMethodManager;

/** 키보드를 기본보다 천천히 올린다. 기기나 키보드가 지원하지 않으면 원래 방식으로 띄운다. */
final class SlowKeyboard {
    /** 시스템 기본(약 0.28초)보다 0.2초쯤 길다. 검색창도 이 시간에 맞춰 변한다. */
    static final int MS = 500;

    /** 검색창은 키보드보다 0.2초 먼저 다 변한다. */
    static final int PILL_MS = MS - 200;

    private static boolean rising;
    private static Object running; // 올리는 중인 WindowInsetsAnimationController

    private SlowKeyboard() { }

    static void show(View field) {
        if (Build.VERSION.SDK_INT >= 30) rise(field);
        else plain(field);
    }

    /** 올라오는 중이었더라도 확실히 내린다. */
    static void hide(View field) {
        if (Build.VERSION.SDK_INT >= 30) drop(field);
        InputMethodManager imm = field.getContext().getSystemService(InputMethodManager.class);
        if (imm != null) imm.hideSoftInputFromWindow(field.getWindowToken(), 0);
    }

    @TargetApi(30)
    private static void drop(View field) {
        if (running instanceof WindowInsetsAnimationController) {
            WindowInsetsAnimationController k = (WindowInsetsAnimationController) running;
            running = null;
            if (!k.isFinished() && !k.isCancelled()) k.finish(false);
        }
        WindowInsetsController c = field.getWindowInsetsController();
        if (c != null) c.hide(WindowInsets.Type.ime());
    }

    private static void plain(View field) {
        InputMethodManager imm = field.getContext().getSystemService(InputMethodManager.class);
        if (imm != null) imm.showSoftInput(field, InputMethodManager.SHOW_IMPLICIT);
    }

    @TargetApi(30)
    private static void rise(View field) {
        WindowInsets now = field.getRootWindowInsets();
        if (rising || now != null && now.isVisible(WindowInsets.Type.ime())) return; // 이미 올라오는 중이거나 올라와 있다
        WindowInsetsController c = field.getWindowInsetsController();
        if (c == null) {
            plain(field);
            return;
        }
        rising = true;
        boolean[] answered = new boolean[1];
        CancellationSignal cancel = new CancellationSignal();
        c.controlWindowInsetsAnimation(WindowInsets.Type.ime(), MS, Ui.EASE, cancel, new WindowInsetsAnimationControlListener() {
            @Override public void onReady(WindowInsetsAnimationController k, int types) {
                answered[0] = true;
                running = k;
                Insets from = k.getHiddenStateInsets(), to = k.getShownStateInsets();
                ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
                a.setDuration(MS);
                a.setInterpolator(Ui.EASE);
                a.addUpdateListener(v -> {
                    if (k.isFinished() || k.isCancelled()) {
                        a.cancel();
                        return;
                    }
                    float f = (float) v.getAnimatedValue();
                    k.setInsetsAndAlpha(Insets.of(0, 0, 0, Math.round(from.bottom + (to.bottom - from.bottom) * f)), 1f, f);
                });
                a.addListener(new AnimatorListenerAdapter() {
                    @Override public void onAnimationEnd(Animator x) {
                        if (!k.isFinished() && !k.isCancelled()) k.finish(true);
                    }
                });
                a.start();
            }

            @Override public void onFinished(WindowInsetsAnimationController k) {
                rising = false;
                running = null;
            }

            @Override public void onCancelled(WindowInsetsAnimationController k) {
                rising = false;
                running = null;
                if (k == null && !answered[0]) { // 시작도 못 했으면 원래 방식으로
                    answered[0] = true;
                    plain(field);
                }
            }
        });
        field.postDelayed(() -> {
            if (!answered[0]) {
                rising = false;
                cancel.cancel();
            }
        }, 600);
    }
}
