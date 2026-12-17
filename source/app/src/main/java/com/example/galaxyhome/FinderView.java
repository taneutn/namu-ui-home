package com.example.galaxyhome;

import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Build;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/** 검색창을 눌렀을 때 먼저 보이는 화면: 추천 앱, 주제별 설정, 최근 검색. */
final class FinderView extends ScrollView {
    interface Host extends AppCell.Actions {
        void openSystem(Intent intent);
        void searchAgain(String text);
        void forgetSearches();
    }

    private final LinearLayout page;
    private final IconCache icons;
    private final Host host;

    FinderView(Context c, IconCache icons, Host host) {
        super(c);
        this.icons = icons;
        this.host = host;
        setVerticalScrollBarEnabled(false);
        setVerticalFadingEdgeEnabled(true);
        setFadingEdgeLength(Ui.dp(c, 28));
        setFillViewport(false);
        page = new LinearLayout(c);
        page.setOrientation(LinearLayout.VERTICAL);
        addView(page, new LayoutParams(-1, -2));
        setVisibility(GONE);
    }

    void show(List<AppEntry> suggested, int columns, List<String> searches) {
        Context c = getContext();
        page.removeAllViews();

        LinearLayout apps = card(R.string.suggested_apps, null);
        CellGrid row = new CellGrid(c, columns, 1);
        for (AppEntry app : suggested.subList(0, Math.min(columns, suggested.size()))) {
            AppCell cell = new AppCell(c, true, host);
            cell.bind(app, icons);
            row.addView(cell);
        }
        apps.addView(row, new LinearLayout.LayoutParams(-1, Ui.cellHeight(c)));

        LinearLayout topics = card(R.string.settings_topics, null);
        LinearLayout chips = chips(topics);
        chip(chips, R.drawable.ic_sound, c.getString(R.string.topic_sound), () -> host.openSystem(new Intent(Settings.ACTION_SOUND_SETTINGS)));
        chip(chips, R.drawable.ic_display, c.getString(R.string.topic_display), () -> host.openSystem(new Intent(Settings.ACTION_DISPLAY_SETTINGS)));
        chip(chips, R.drawable.ic_shield, c.getString(R.string.topic_security), () -> host.openSystem(new Intent(Settings.ACTION_SECURITY_SETTINGS)));
        chip(chips, R.drawable.ic_bell, c.getString(R.string.topic_alerts), () -> host.openSystem(new Intent(
                Build.VERSION.SDK_INT >= 33 ? Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS : Settings.ACTION_APPLICATION_SETTINGS)));
        chip(chips, R.drawable.ic_battery, c.getString(R.string.topic_battery), () -> host.openSystem(new Intent(Intent.ACTION_POWER_USAGE_SUMMARY)));
        chip(chips, R.drawable.ic_settings, c.getString(R.string.topic_all), () -> host.openSystem(new Intent(Settings.ACTION_SETTINGS)));

        if (searches.isEmpty()) return;
        LinearLayout recent = card(R.string.recent_searches, host::forgetSearches);
        LinearLayout words = chips(recent);
        for (String s : searches) chip(words, R.drawable.ic_search, s, () -> host.searchAgain(s));
    }

    private LinearLayout card(int title, Runnable clear) {
        Context c = getContext();
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.round(0x59101114, Ui.dp(c, 26)));
        card.setPadding(Ui.dp(c, 8), Ui.dp(c, 14), Ui.dp(c, 8), Ui.dp(c, 12));
        LinearLayout head = new LinearLayout(c);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(Ui.dp(c, 12), 0, Ui.dp(c, 8), Ui.dp(c, 8));
        TextView name = Ui.text(c, c.getString(title), 16, 0xFFFFFFFF);
        name.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        head.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        if (clear != null) {
            TextView t = Ui.springy(Ui.text(c, c.getString(R.string.clear_all), 13.5f, 0xCCFFFFFF));
            t.setPadding(Ui.dp(c, 8), Ui.dp(c, 6), Ui.dp(c, 8), Ui.dp(c, 6));
            t.setOnClickListener(v -> clear.run());
            head.addView(t);
        }
        card.addView(head);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Ui.dp(c, 10);
        page.addView(card, lp);
        return card;
    }

    private LinearLayout chips(LinearLayout card) {
        HorizontalScrollView scroller = new HorizontalScrollView(getContext());
        scroller.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(getContext());
        row.setPadding(Ui.dp(getContext(), 6), 0, Ui.dp(getContext(), 6), 0);
        scroller.addView(row);
        card.addView(scroller);
        return row;
    }

    private void chip(LinearLayout row, int icon, String text, Runnable action) {
        Context c = getContext();
        LinearLayout chip = new LinearLayout(c);
        chip.setGravity(Gravity.CENTER_VERTICAL);
        chip.setPadding(Ui.dp(c, 14), 0, Ui.dp(c, 18), 0);
        chip.setBackground(Ui.glass(c, 0x2EFFFFFF, Ui.dp(c, 20)));
        ImageView v = new ImageView(c);
        v.setImageResource(icon);
        chip.addView(v, new LinearLayout.LayoutParams(Ui.dp(c, 18), Ui.dp(c, 18)));
        TextView t = Ui.text(c, text, 14, 0xFFFFFFFF);
        t.setMaxLines(1);
        t.setPadding(Ui.dp(c, 9), 0, 0, 0);
        chip.addView(t);
        chip.setOnClickListener(x -> action.run());
        Ui.springy(chip);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, Ui.dp(c, 40));
        lp.leftMargin = lp.rightMargin = Ui.dp(c, 4);
        row.addView(chip, lp);
    }

    void appear() {
        for (int i = 0; i < page.getChildCount(); i++) { // 카드가 차례로 떠오른다
            View v = page.getChildAt(i);
            v.setAlpha(0f);
            v.setTranslationY(Ui.dp(getContext(), 28));
            v.animate().alpha(1f).translationY(0).setStartDelay(90L * i).setDuration(Ui.SLOW).setInterpolator(Ui.EASE).start();
        }
    }
}
