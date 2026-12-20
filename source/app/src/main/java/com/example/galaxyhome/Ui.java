package com.example.galaxyhome;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.widget.TextView;

/** 화면 전체에서 함께 쓰는 치수, 모양, 글꼴, 움직임. */
final class Ui {
    static final Interpolator EASE = new PathInterpolator(0.3f, 0.35f, 0.1f, 1f);

    /** 설정에서 고른 모양. MainActivity가 화면을 만들기 전에 채운다. */
    static float iconScale = 1f;
    static boolean homeLabels = true, badges = true, badgeDot, appsButton, wide = true;

    static void read(Prefs p) {
        iconScale = 1f + p.iconStep() * 0.125f;
        homeLabels = p.flag(Prefs.HOME_LABELS, true);
        badges = p.flag(Prefs.BADGES, true);
        badgeDot = p.flag(Prefs.BADGE_DOT, false);
        wide = p.flag(Prefs.WIDE, true);
        appsButton = p.flag(Prefs.APPS_BUTTON, false);
    }

    /** 살짝 넘쳤다가 돌아오는 탄력 있는 움직임. */
    static final Interpolator SPRING = new PathInterpolator(0.3f, 1.55f, 0.5f, 1f);

    /** 누르면 부드럽게 작아지고, 떼면 탄력 있게 돌아온다. */
    static <T extends android.view.View> T springy(T v) {
        android.animation.StateListAnimator a = new android.animation.StateListAnimator();
        a.addState(new int[]{android.R.attr.state_pressed}, scale(v, 0.93f, FAST, EASE));
        a.addState(new int[0], scale(v, 1f, BASE, SPRING));
        v.setStateListAnimator(a);
        return v;
    }

    private static android.animation.Animator scale(android.view.View v, float to, int ms, Interpolator how) {
        android.animation.ObjectAnimator a = android.animation.ObjectAnimator.ofPropertyValuesHolder(v,
                android.animation.PropertyValuesHolder.ofFloat(android.view.View.SCALE_X, to),
                android.animation.PropertyValuesHolder.ofFloat(android.view.View.SCALE_Y, to));
        a.setDuration(ms);
        a.setInterpolator(how);
        return a;
    }

    // 홈 화면과 앱스 화면의 검색창은 크기와 색이 같다
    static final int SEARCH_COLOR = 0x8C1C1E24;

    static int searchWidth(Context c) {
        int width = c.getResources().getConfiguration().screenWidthDp;
        return dp(c, Math.max(170, 0.49f * (width < 600 ? width - 48 : Math.max(420, Math.min(680, width * 0.5f)))));
    }

    /** 검색창은 누르면 가로로 30% 늘어난다. */
    static final float SEARCH_STRETCH = 1.3f;

    /** 폴더 창 뒤 블러 강도(최대 40dp 기준 60%). */
    static final float FOLDER_BLUR = 0.6f;

    /** 늘어난 길이. 좁은 화면에서도 안내 문구가 잘리지 않을 만큼은 된다. */
    static int searchWide(Context c) {
        return Math.max(Math.round(searchWidth(c) * SEARCH_STRETCH), Math.min(dp(c, 310), c.getResources().getDisplayMetrics().widthPixels - dp(c, 32)));
    }

    static void animateWidth(android.view.View v, int to, int ms) {
        Object running = v.getTag(R.id.width_animator);
        if (running instanceof android.animation.ValueAnimator) ((android.animation.ValueAnimator) running).cancel();
        android.animation.ValueAnimator a = android.animation.ValueAnimator.ofInt(v.getLayoutParams().width, to);
        a.setDuration(ms);
        a.setInterpolator(EASE);
        a.addUpdateListener(x -> {
            v.getLayoutParams().width = (int) x.getAnimatedValue();
            v.requestLayout();
        });
        v.setTag(R.id.width_animator, a);
        a.start();
    }

    static int searchHeight(Context c) { return dp(c, 50); }

    /** 바탕화면의 대표 색 세 가지. 알 수 없으면 차분한 남회색. */
    static int[] wall = {0xFF3A4152, 0xFF2E3442, 0xFF353C4A};

    /** 폴더 창의 바탕색. 앱스 화면은 바탕화면이 어둡게 깔리므로 그만큼 어둡게 맞춘다. */
    static int[] folderTone(boolean dimmed, int chosen) {
        if (chosen != FolderStore.DEFAULT_COLOR) { // 직접 고른 색
            int c = chosen | 0xFF000000;
            return new int[]{mix(c, 0xFFFFFFFF, 0.2f), c, mix(c, 0xFF000000, 0.14f)};
        }
        int[] out = new int[3];
        for (int i = 0; i < 3; i++) {
            int c = mix(wall[i], wall[0], 0.35f);       // 색끼리 너무 튀지 않게 섞고
            if (dimmed) c = mix(c, 0xFF000000, 0.5f);   // 앱스 화면의 어두운 막을 반영한 뒤
            out[i] = mix(c, 0xFFFFFFFF, 0.1f);          // 배경보다 살짝 밝게 띄운다
        }
        return out;
    }

    static int mix(int a, int b, float part) {
        return android.graphics.Color.rgb(
                Math.round(android.graphics.Color.red(a) * (1 - part) + android.graphics.Color.red(b) * part),
                Math.round(android.graphics.Color.green(a) * (1 - part) + android.graphics.Color.green(b) * part),
                Math.round(android.graphics.Color.blue(a) * (1 - part) + android.graphics.Color.blue(b) * part));
    }

    // 움직임의 길이는 세 가지만 쓴다: 사라지거나 눌릴 때, 보통, 화면 전체가 바뀔 때
    static final int FAST = 240, BASE = 420, SLOW = 560;

    /** 다른 화면을 열 때의 공통 움직임. */
    static android.os.Bundle opening(Context c) {
        return android.app.ActivityOptions.makeCustomAnimation(c, R.anim.screen_in, R.anim.screen_hold).toBundle();
    }

    static void show(android.app.AlertDialog.Builder b) {
        android.app.AlertDialog d = b.create();
        if (d.getWindow() != null) d.getWindow().setWindowAnimations(R.style.DialogMotion);
        d.show();
    }

    private Ui() { }

    static int dp(Context c, float value) {
        return Math.round(value * c.getResources().getDisplayMetrics().density);
    }

    /** 작은 쪽 폭이 600dp 이상이면 태블릿(또는 펼친 폴더블)으로 본다. */
    static boolean tablet(Context c) {
        return c.getResources().getConfiguration().smallestScreenWidthDp >= 600;
    }

    /** 지금 창의 폭에 맞는 열 수. 휴대폰 4열, 태블릿 세로 6열, 가로 8열이 된다. */
    static int columns(Context c) {
        int width = c.getResources().getConfiguration().screenWidthDp;
        return width < 600 ? 4 : width < 960 ? 6 : 8;
    }

    static int iconSize(Context c) { return dp(c, (tablet(c) ? 70 : 64) * iconScale); }

    static int cellHeight(Context c) { return dp(c, (tablet(c) ? 116 : 108) + (tablet(c) ? 70 : 64) * (iconScale - 1)); }

    static int side(Context c) {
        int width = c.getResources().getConfiguration().screenWidthDp;
        return dp(c, tablet(c) ? Math.max(14, width * (wide ? 0.015f : 0.07f)) : wide ? 8 : 14);
    }

    /** 기본은 화면 가장자리까지 쓰고, 설정을 끄면 가운데로 모은다. */
    static int homeSide(Context c) {
        int width = c.getResources().getConfiguration().screenWidthDp;
        return tablet(c) && !wide ? dp(c, width * (width >= 960 ? 0.14f : 0.06f)) : side(c);
    }

    static GradientDrawable round(int color, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    /** 바탕화면 위에 뜨는 반투명 유리 느낌의 배경. */
    static Drawable glass(Context c, int color, float radius) {
        GradientDrawable d = round(color, radius);
        d.setStroke(Math.max(1, dp(c, 0.7f)), 0x40FFFFFF);
        return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), d, round(Color.WHITE, radius));
    }

    static Drawable ripple(Context c, float radius) {
        return new RippleDrawable(ColorStateList.valueOf(c.getColor(R.color.ripple)), null, round(Color.WHITE, radius));
    }

    static Typeface medium() {
        return Typeface.create("sans-serif-medium", Typeface.NORMAL);
    }

    static TextView text(Context c, CharSequence value, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(value);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    static float clamp(float v) {
        return Math.max(0f, Math.min(1f, v));
    }
}
