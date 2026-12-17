package com.example.galaxyhome;

import android.content.Context;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 아이콘과 이름으로 이루어진 앱 한 칸. */
final class AppCell extends LinearLayout {
    interface Actions {
        void open(AppEntry app, View icon);
        void menu(AppEntry app, AppCell cell);
    }

    final ImageView icon;
    final TextView label;
    AppEntry app;

    AppCell(Context c, boolean showLabel, Actions actions) {
        super(c);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER);
        icon = new ImageView(c);
        addView(icon, new LayoutParams(Ui.iconSize(c), Ui.iconSize(c)));
        label = Ui.text(c, "", Ui.tablet(c) ? 13.5f : 12, 0xFFFFFFFF);
        label.setGravity(Gravity.CENTER_HORIZONTAL);
        label.setMaxLines(1);
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setPadding(Ui.dp(c, 4), Ui.dp(c, 6), Ui.dp(c, 4), 0);
        if (showLabel) addView(label, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        setOnClickListener(v -> { if (app != null) actions.open(app, icon); });
        setOnLongClickListener(v -> {
            if (app == null) return false;
            actions.menu(app, this);
            return true;
        });
    }

    void bind(AppEntry entry, IconCache icons) {
        app = entry;
        ghost(false);
        hovered = NONE;
        icon.setScaleX(1f);
        icon.setScaleY(1f);
        icon.animate().cancel();
        icon.setAlpha(1f);
        if (entry == null) {
            icon.setTag(null);
            icon.setImageBitmap(null);
            label.setText("");
            setContentDescription(null);
        } else {
            icons.into(icon, entry);
            label.setText(entry.label);
            setContentDescription(entry.label);
        }
        setClickable(entry != null);
        setLongClickable(entry != null);
        setFocusable(entry != null);
    }

    /** 끌고 있는 앱이 들어갈 자리를 비워 보여준다. */
    void ghost(boolean on) {
        icon.setVisibility(on ? INVISIBLE : VISIBLE);
        label.setVisibility(on ? INVISIBLE : VISIBLE);
    }

    /** 홈 화면에서는 바탕화면 밝기에 맞춰 글자색을 바꾼다. */
    void darkText(boolean dark) {
        label.setTextColor(dark ? 0xFF1B1C1F : 0xFFFFFFFF);
        label.setShadowLayer(dark ? 0 : Ui.dp(getContext(), 2), 0, Ui.dp(getContext(), 0.7f), 0x66000000);
    }

    private static final android.graphics.Paint BADGE = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

    /** 여러 개 선택 중이면 고른 앱의 id, 아니면 null. */
    static java.util.Set<String> selected;
    static final int NONE = 0, MERGE = 1, PLACE = 2;
    private int hovered;

    /** 다른 앱을 끌고 이 위에 왔을 때: 폴더가 될 자리를 보여준다. */
    void hover(int mode) {
        if (hovered == mode) return;
        hovered = mode;
        boolean on = mode == MERGE;
        icon.animate().scaleX(on ? 0.8f : 1f).scaleY(on ? 0.8f : 1f).setDuration(Ui.FAST).setInterpolator(Ui.EASE).start();
        invalidate();
    }

    private void drawMark(android.graphics.Canvas canvas) {
        float r = Ui.dp(getContext(), 10), x = icon.getLeft() + r * 0.7f, y = icon.getTop() + r * 0.7f;
        boolean on = selected.contains(app.id);
        BADGE.setColor(on ? 0xFF3E82F7 : 0x80202228);
        canvas.drawCircle(x, y, r, BADGE);
        BADGE.setStyle(android.graphics.Paint.Style.STROKE);
        BADGE.setStrokeWidth(Ui.dp(getContext(), 1.8f));
        BADGE.setColor(0xFFFFFFFF);
        if (on) {
            canvas.drawLine(x - r * 0.42f, y, x - r * 0.08f, y + r * 0.36f, BADGE);
            canvas.drawLine(x - r * 0.08f, y + r * 0.36f, x + r * 0.46f, y - r * 0.32f, BADGE);
        } else canvas.drawCircle(x, y, r, BADGE);
        BADGE.setStyle(android.graphics.Paint.Style.FILL);
    }

    /** 아이콘 오른쪽 위에 알림 개수를 그린다. */
    @Override protected void dispatchDraw(android.graphics.Canvas canvas) {
        if (hovered == PLACE) { // 놓일 자리 윤곽선
            float round = icon.getWidth() * 0.4f;
            BADGE.setStyle(android.graphics.Paint.Style.STROKE);
            BADGE.setStrokeWidth(Ui.dp(getContext(), 1.8f));
            BADGE.setColor(0xCC000000 | label.getCurrentTextColor() & 0xFFFFFF); // 밝은 폴더 창에서는 어둡게
            canvas.drawRoundRect(icon.getLeft(), icon.getTop(), icon.getRight(), icon.getBottom(), round, round, BADGE);
            BADGE.setStyle(android.graphics.Paint.Style.FILL);
        }
        if (hovered == MERGE) {
            float more = Ui.dp(getContext(), 5), round = icon.getWidth() * 0.42f;
            BADGE.setColor(0x73FFFFFF);
            canvas.drawRoundRect(icon.getLeft() - more, icon.getTop() - more, icon.getRight() + more, icon.getBottom() + more, round, round, BADGE);
        }
        super.dispatchDraw(canvas);
        if (selected != null && app != null && !app.isFolder()) drawMark(canvas);
        int count = Ui.badges && icon.getVisibility() == VISIBLE ? BadgeService.count(app) : 0;
        if (count <= 0) return;
        if (Ui.badgeDot) {
            BADGE.setColor(0xFFF4511E);
            float d = Ui.dp(getContext(), 5.5f);
            canvas.drawCircle(icon.getRight() - d, icon.getTop() + d, d, BADGE);
            return;
        }
        String text = count > 999 ? "999+" : String.valueOf(count);
        float h = Ui.dp(getContext(), 19);
        BADGE.setTextSize(Ui.dp(getContext(), 11.5f));
        BADGE.setTypeface(Ui.medium());
        BADGE.setTextAlign(android.graphics.Paint.Align.CENTER);
        float w = Math.max(h, BADGE.measureText(text) + Ui.dp(getContext(), 11));
        float right = Math.min(getWidth(), icon.getRight() + Ui.dp(getContext(), 5)), top = Math.max(0, icon.getTop() - Ui.dp(getContext(), 5));
        BADGE.setColor(0xFFF4511E);
        canvas.drawRoundRect(right - w, top, right, top + h, h / 2, h / 2, BADGE);
        BADGE.setColor(0xFFFFFFFF);
        canvas.drawText(text, right - w / 2, top + h / 2 - (BADGE.ascent() + BADGE.descent()) / 2, BADGE);
    }

    /** 칸이 작아지면 아이콘도 함께 줄어 이름이 잘리지 않는다. */
    @Override protected void onMeasure(int ws, int hs) {
        Context c = getContext();
        int w = MeasureSpec.getSize(ws), h = MeasureSpec.getSize(hs);
        int text = label.getParent() == null ? Ui.dp(c, 6) : Ui.dp(c, Ui.tablet(c) ? 30 : 27);
        int size = Ui.iconSize(c);
        if (MeasureSpec.getMode(ws) != MeasureSpec.UNSPECIFIED) size = Math.min(size, Math.round(w * 0.82f));
        if (MeasureSpec.getMode(hs) != MeasureSpec.UNSPECIFIED) size = Math.min(size, h - text);
        size = Math.max(Ui.dp(c, 24), size);
        icon.getLayoutParams().width = size;
        icon.getLayoutParams().height = size;
        icon.forceLayout();
        super.onMeasure(ws, hs);
    }

    @Override protected void drawableStateChanged() {
        super.drawableStateChanged();
        float scale = isPressed() ? 0.88f : 1f;
        icon.animate().scaleX(scale).scaleY(scale).setDuration(isPressed() ? Ui.FAST : Ui.BASE).setInterpolator(isPressed() ? Ui.EASE : Ui.SPRING).start();
    }
}
