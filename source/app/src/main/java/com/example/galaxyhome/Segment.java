package com.example.galaxyhome;

import android.content.Context;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 두 가지 중 하나를 고르는 알약 모양 버튼. */
final class Segment extends LinearLayout {
    private final TextView[] parts = new TextView[2];

    Segment(Context c, int first, int second, int selected, GlassMenu.Choice choice) {
        super(c);
        int pad = Ui.dp(c, 3);
        setPadding(pad, pad, pad, pad);
        setBackground(Ui.round(c.getColor(R.color.divider), Ui.dp(c, 20)));
        int[] labels = {first, second};
        for (int i = 0; i < 2; i++) {
            int index = i;
            TextView t = Ui.text(c, c.getString(labels[i]), 13.5f, 0);
            t.setGravity(Gravity.CENTER);
            t.setMinWidth(Ui.dp(c, 58));
            t.setPadding(Ui.dp(c, 12), 0, Ui.dp(c, 12), 0);
            t.setOnClickListener(v -> {
                select(index);
                choice.set(index);
            });
            parts[i] = Ui.springy(t);
            addView(t, new LayoutParams(LayoutParams.WRAP_CONTENT, Ui.dp(c, 34)));
        }
        select(selected);
    }

    /** 지금은 뜻이 없는 선택일 때 흐리게 하고 누르지 못하게 한다. */
    Segment enable(boolean on) {
        setAlpha(on ? 1f : 0.38f);
        for (TextView t : parts) t.setEnabled(on);
        return this;
    }

    void select(int index) {
        for (int i = 0; i < 2; i++) {
            boolean on = i == index;
            parts[i].setSelected(on);
            parts[i].setTypeface(on ? Ui.medium() : android.graphics.Typeface.DEFAULT);
            parts[i].setTextColor(on ? 0xFFFFFFFF : getContext().getColor(R.color.text_sub));
            parts[i].setBackground(on ? Ui.round(getContext().getColor(R.color.accent), Ui.dp(getContext(), 17)) : null);
        }
    }
}
