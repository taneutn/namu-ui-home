package com.example.galaxyhome;

import android.content.Context;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;

/** 아이콘 근처에 뜨는 둥근 메뉴. */
final class GlassMenu {
    private final Context context;
    private final LinearLayout box;
    private PopupWindow window;
    private LinearLayout buttons;
    private boolean passive;

    GlassMenu(Context c) {
        context = c;
        box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Ui.round(c.getColor(R.color.popup), Ui.dp(c, 26)));
        box.setClipToOutline(true);
        box.setPadding(0, Ui.dp(c, 8), 0, Ui.dp(c, 8));
    }

    /** 앱이 제공하는 바로가기 한 줄. */
    GlassMenu shortcut(android.graphics.drawable.Drawable icon, CharSequence text, Runnable action) {
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(context, 22), Ui.dp(context, 6), Ui.dp(context, 22), Ui.dp(context, 6));
        row.setBackground(Ui.ripple(context, 0));
        ImageView image = new ImageView(context);
        image.setImageDrawable(icon);
        row.addView(image, new LinearLayout.LayoutParams(Ui.dp(context, 32), Ui.dp(context, 32)));
        TextView label = Ui.text(context, text, 15.5f, context.getColor(R.color.text));
        label.setMaxLines(1);
        label.setMaxWidth(Ui.dp(context, 230));
        label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        label.setPadding(Ui.dp(context, 16), 0, 0, 0);
        row.addView(label);
        row.setOnClickListener(v -> {
            dismiss();
            action.run();
        });
        box.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return this;
    }

    /** 아이콘 없이 글자만 있는 항목. 지금 고른 것에는 체크 표시가 붙는다. */
    GlassMenu item(int text, boolean checked, Runnable action) {
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Ui.dp(context, 50));
        row.setPadding(Ui.dp(context, 24), 0, Ui.dp(context, 20), 0);
        row.setBackground(Ui.ripple(context, 0));
        TextView label = Ui.text(context, context.getString(text), 16.5f, context.getColor(checked ? R.color.accent : R.color.text));
        label.setPadding(0, 0, Ui.dp(context, 16), 0);
        row.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        if (checked) {
            ImageView check = new ImageView(context);
            check.setImageResource(R.drawable.ic_check);
            check.setColorFilter(context.getColor(R.color.accent));
            row.addView(check, new LinearLayout.LayoutParams(Ui.dp(context, 20), Ui.dp(context, 20)));
        }
        row.setSelected(checked);
        row.setOnClickListener(v -> {
            dismiss();
            action.run();
        });
        box.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return this;
    }

    /** 맨 위의 이름과 정보 버튼. */
    GlassMenu title(CharSequence text, Runnable info) {
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(context, 54), Ui.dp(context, 4), Ui.dp(context, 10), Ui.dp(context, 8));
        TextView t = Ui.text(context, text, 17.5f, context.getColor(R.color.text));
        t.setTypeface(Ui.medium());
        t.setGravity(Gravity.CENTER);
        t.setMaxLines(1);
        t.setMaxWidth(Ui.dp(context, 190));
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        ImageView i = new ImageView(context);
        i.setImageResource(R.drawable.ic_info);
        i.setColorFilter(context.getColor(R.color.text));
        int pad = Ui.dp(context, 10);
        i.setPadding(pad, pad, pad, pad);
        i.setContentDescription(context.getString(R.string.app_info));
        i.setBackground(Ui.ripple(context, Ui.dp(context, 22)));
        Ui.springy(i);
        i.setOnClickListener(v -> {
            dismiss();
            info.run();
        });
        row.addView(i, new LinearLayout.LayoutParams(Ui.dp(context, 44), Ui.dp(context, 44)));
        box.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return this;
    }

    /** 이름 아래에 가로로 늘어놓는 아이콘 버튼. */
    GlassMenu button(int icon, int text, Runnable action) {
        if (buttons == null) {
            View line = new View(context);
            line.setBackgroundColor(context.getColor(R.color.divider));
            box.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(context, 0.8f))));
            buttons = new LinearLayout(context);
            buttons.setPadding(Ui.dp(context, 8), Ui.dp(context, 6), Ui.dp(context, 8), 0);
            box.addView(buttons, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        LinearLayout b = new LinearLayout(context);
        b.setOrientation(LinearLayout.VERTICAL);
        b.setGravity(Gravity.CENTER_HORIZONTAL);
        b.setPadding(Ui.dp(context, 4), Ui.dp(context, 10), Ui.dp(context, 4), Ui.dp(context, 8));
        b.setBackground(Ui.ripple(context, Ui.dp(context, 16)));
        ImageView i = new ImageView(context);
        i.setImageResource(icon);
        i.setColorFilter(context.getColor(R.color.text));
        b.addView(i, new LinearLayout.LayoutParams(Ui.dp(context, 25), Ui.dp(context, 25)));
        TextView t = Ui.text(context, context.getString(text), 12.5f, context.getColor(R.color.text));
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, Ui.dp(context, 6), 0, 0);
        b.addView(t);
        b.setOnClickListener(v -> {
            dismiss();
            action.run();
        });
        Ui.springy(b);
        buttons.addView(b, new LinearLayout.LayoutParams(Ui.dp(context, 82), ViewGroup.LayoutParams.MATCH_PARENT, 1));
        return this;
    }

    /** 메뉴 바깥의 터치를 뒤 화면(위젯 크기 조절 테두리)으로 넘긴다. */
    GlassMenu passive() {
        passive = true;
        return this;
    }

    GlassMenu add(int icon, int text, Runnable action) {
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Ui.dp(context, 50));
        row.setPadding(Ui.dp(context, 20), 0, Ui.dp(context, 24), 0);
        row.setBackground(Ui.ripple(context, 0));
        ImageView image = new ImageView(context);
        image.setImageResource(icon);
        image.setColorFilter(context.getColor(R.color.text));
        row.addView(image, new LinearLayout.LayoutParams(Ui.dp(context, 22), Ui.dp(context, 22)));
        TextView label = Ui.text(context, context.getString(text), 15.5f, context.getColor(R.color.text));
        label.setPadding(Ui.dp(context, 14), 0, 0, 0);
        row.addView(label);
        row.setOnClickListener(v -> {
            dismiss();
            action.run();
        });
        box.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return this;
    }

    interface Choice { void set(int index); }

    /** 이름 옆에서 둘 중 하나를 바로 고르는 줄. 골라도 메뉴는 닫히지 않는다. */
    GlassMenu choose(int title, int first, int second, int selected, Choice choice) {
        return control(title, new Segment(context, first, second, selected, choice));
    }

    GlassMenu step(int title, int value, int automatic, Choice choice) {
        return control(title, new Stepper(context, value, automatic, choice));
    }

    GlassMenu size(int title, int value, int max, Stepper.Change change) {
        return control(title, new Stepper(context, value, 0, 1, max, change));
    }

    private GlassMenu control(int title, View control) {
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(context, 20), Ui.dp(context, 5), Ui.dp(context, 14), Ui.dp(context, 5));
        TextView label = Ui.text(context, context.getString(title), 15, context.getColor(R.color.text));
        label.setPadding(0, 0, Ui.dp(context, 18), 0);
        row.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        row.addView(control);
        box.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return this;
    }

    GlassMenu show(View root, Rect anchor) {
        box.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        int w = Math.max(Ui.dp(context, 190), box.getMeasuredWidth()), h = box.getMeasuredHeight();
        int margin = Ui.dp(context, 12), gap = Ui.dp(context, 8);
        int x = Math.max(margin, Math.min(root.getWidth() - w - margin, anchor.centerX() - w / 2));
        boolean above = anchor.top - h - gap > Ui.dp(context, 40);
        int y = above ? anchor.top - h - gap : Math.min(anchor.bottom + gap, root.getHeight() - h - margin);

        window = new PopupWindow(box, w, h, !passive);
        window.setBackgroundDrawable(new ColorDrawable(0));
        window.setOutsideTouchable(!passive);
        window.setAnimationStyle(R.style.MenuAnimation);
        window.setClippingEnabled(false);
        window.setElevation(Ui.dp(context, 14));
        window.showAtLocation(root, Gravity.TOP | Gravity.START, x, y);

        box.setPivotX(Math.max(0, Math.min(w, anchor.centerX() - x)));
        box.setPivotY(above ? h : 0);
        box.setScaleX(0.6f);
        box.setScaleY(0.6f);
        box.setAlpha(0f);
        box.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(Ui.BASE).setInterpolator(Ui.SPRING).start();
        return this;
    }

    void dismiss() {
        if (window != null && window.isShowing()) window.dismiss();
        window = null;
    }
}
