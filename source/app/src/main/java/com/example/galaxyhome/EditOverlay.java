package com.example.galaxyhome;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 홈 화면 편집 모드의 위쪽(기본 페이지, 삭제)과 아래쪽(추가, 배경화면, 위젯, 정렬, 설정) 버튼. */
final class EditOverlay extends FrameLayout {
    interface Host {
        void makeMain();
        void deletePage();
        void newPage();
        void wallpaper();
        void widgets();
        void tidy();
        void settings();
    }

    private final LinearLayout top, bottom;
    private final ImageView main, delete;
    private View tidyBox;
    private boolean selecting;

    EditOverlay(Context c, Host host) {
        super(c);
        top = new LinearLayout(c);
        main = icon(R.drawable.ic_home, R.string.main_page);
        main.setOnClickListener(v -> host.makeMain());
        delete = icon(R.drawable.ic_delete, R.string.remove_page);
        delete.setOnClickListener(v -> host.deletePage());
        int size = Ui.dp(c, 48);
        top.addView(main, new LinearLayout.LayoutParams(size, size));
        top.addView(new View(c), new LinearLayout.LayoutParams(0, 1, 1));
        top.addView(delete, new LinearLayout.LayoutParams(size, size));
        addView(top, new LayoutParams(-1, size, Gravity.TOP));

        bottom = new LinearLayout(c);
        bottom.setGravity(Gravity.CENTER);
        button(R.drawable.ic_add, R.string.add_page, host::newPage);
        button(R.drawable.ic_wallpaper, R.string.section_wallpaper, host::wallpaper);
        button(R.drawable.ic_widget, R.string.widgets, host::widgets);
        tidyBox = button(R.drawable.ic_sort, R.string.tidy, host::tidy);
        button(R.drawable.ic_settings, R.string.settings, host::settings);
        addView(bottom, new LayoutParams(-1, Ui.dp(c, 84), Gravity.BOTTOM));
        setVisibility(GONE);
    }

    /** 앱을 여러 개 고르는 동안에는 위쪽 버튼을 숨긴다. */
    void topVisible(boolean on) {
        selecting = !on;
        top.setVisibility(on ? VISIBLE : INVISIBLE);
    }

    private ImageView icon(int image, int description) {
        ImageView v = new ImageView(getContext());
        v.setImageResource(image);
        int pad = Ui.dp(getContext(), 11);
        v.setPadding(pad, pad, pad, pad);
        v.setBackground(Ui.ripple(getContext(), Ui.dp(getContext(), 24)));
        Ui.springy(v);
        v.setContentDescription(getContext().getString(description));
        return v;
    }

    private View button(int image, int text, Runnable action) {
        Context c = getContext();
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackground(Ui.ripple(c, Ui.dp(c, 20)));
        ImageView v = new ImageView(c);
        v.setImageResource(image);
        box.addView(v, new LinearLayout.LayoutParams(Ui.dp(c, 28), Ui.dp(c, 28)));
        TextView label = Ui.text(c, c.getString(text), 13.5f, 0xFFFFFFFF);
        label.setGravity(Gravity.CENTER);
        label.setPadding(0, Ui.dp(c, 8), 0, 0);
        box.addView(label);
        box.setOnClickListener(x -> action.run());
        Ui.springy(box);
        bottom.addView(box, new LinearLayout.LayoutParams(0, -1, 1f)); // 버튼이 늘어도 균등하게 나뉜다
        return box;
    }

    View tidyButton() { return tidyBox; }

    void place(int insetTop, int insetBottom, int width) {
        LayoutParams t = (LayoutParams) top.getLayoutParams();
        t.topMargin = insetTop + Ui.dp(getContext(), 6);
        t.leftMargin = t.rightMargin = Math.round(width * (1 - HomeView.EDIT_SCALE) / 2) + Ui.dp(getContext(), 14);
        ((LayoutParams) bottom.getLayoutParams()).bottomMargin = insetBottom + Ui.dp(getContext(), 8);
        requestLayout();
    }

    /** page가 '새 페이지' 칸이면 위쪽 버튼을 숨긴다. */
    void state(boolean isMain, boolean canDelete, boolean onNewPage) {
        top.setVisibility(selecting || onNewPage ? INVISIBLE : VISIBLE);
        main.setAlpha(isMain ? 1f : 0.45f);
        delete.setAlpha(canDelete ? 1f : 0.3f);
        delete.setEnabled(canDelete);
    }

    void show(boolean on) {
        animate().cancel();
        if (on) {
            setAlpha(0f);
            setVisibility(VISIBLE);
            for (int i = 0; i < bottom.getChildCount(); i++) { // 버튼이 하나씩 올라온다
                View b = bottom.getChildAt(i);
                b.setTranslationY(Ui.dp(getContext(), 36));
                b.setAlpha(0f);
                b.animate().translationY(0).alpha(1f).setStartDelay(50 * i).setDuration(Ui.BASE).setInterpolator(Ui.EASE).start();
            }
            animate().alpha(1f).setDuration(Ui.BASE).setInterpolator(Ui.EASE).withEndAction(null).start();
        } else {
            animate().alpha(0f).setDuration(Ui.FAST).setInterpolator(Ui.EASE).withEndAction(() -> setVisibility(GONE)).start();
        }
    }
}
