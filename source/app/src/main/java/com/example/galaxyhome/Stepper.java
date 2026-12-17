package com.example.galaxyhome;

import android.content.Context;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 빼기와 더하기 버튼으로 그리드 칸 수를 고른다. 최솟값보다 작아지면 자동이 된다. */
final class Stepper extends LinearLayout {
    private final TextView number;
    private final int automatic;
    /** 바꿀 수 없으면 false를 돌려준다. */
    interface Change { boolean to(int value); }

    private final Change change;
    private final int min, max;
    private int value;

    Stepper(Context c, int value, int automatic, GlassMenu.Choice choice) {
        this(c, value, automatic, Prefs.GRID_MIN, Prefs.GRID_MAX, v -> {
            choice.set(v);
            return true;
        });
    }

    /** automatic이 0이면 자동 없이 min에서 멈춘다. */
    Stepper(Context c, int value, int automatic, int min, int max, Change change) {
        super(c);
        this.min = min;
        this.max = max;
        this.value = value;
        this.automatic = automatic;
        this.change = change;
        setGravity(Gravity.CENTER_VERTICAL);
        setBackground(Ui.round(c.getColor(R.color.divider), Ui.dp(c, 20)));
        addView(button(R.drawable.ic_remove, R.string.fewer, -1));
        number = Ui.text(c, "", 14.5f, c.getColor(R.color.text));
        number.setTypeface(Ui.medium());
        number.setGravity(Gravity.CENTER);
        addView(number, new LayoutParams(Ui.dp(c, 42), LayoutParams.WRAP_CONTENT));
        addView(button(R.drawable.ic_add, R.string.more_cells, 1));
        draw();
    }

    private ImageView button(int icon, int description, int delta) {
        Context c = getContext();
        ImageView v = new ImageView(c);
        v.setImageResource(icon);
        v.setColorFilter(c.getColor(R.color.text));
        int pad = Ui.dp(c, 10);
        v.setPadding(pad, pad, pad, pad);
        v.setBackground(Ui.ripple(c, Ui.dp(c, 20)));
        v.setContentDescription(c.getString(description));
        Ui.springy(v);
        v.setLayoutParams(new LayoutParams(Ui.dp(c, 40), Ui.dp(c, 40)));
        v.setOnClickListener(x -> {
            int next = Math.min(max, value == 0 ? Math.max(min, automatic + delta) : value + delta);
            if (next < min) next = automatic > 0 ? 0 : min;
            if (next == value || !change.to(next)) return;
            value = next;
            draw();
        });
        return v;
    }

    private void draw() {
        if (value == 0) number.setText(R.string.auto);
        else number.setText(String.valueOf(value));
    }
}
