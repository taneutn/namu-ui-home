package com.example.galaxyhome;

import android.app.Activity;
import android.graphics.Rect;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

/** 홈과 앱스 화면에서 숨길 앱을 고른다. 숨긴 앱이 위에 모인다. */
public class HideAppsActivity extends SubActivity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        MainActivity.edgeToEdge(this);
        MainActivity.lightBars(this, getResources().getBoolean(R.bool.light_bars));
        Prefs prefs = new Prefs(this);
        AppRepository repository = AppRepository.get(this);
        List<String> hidden = prefs.ids(Prefs.HIDDEN);
        List<AppEntry> apps = new ArrayList<>();
        for (AppEntry a : repository.apps(Prefs.SORT_NAME)) if (hidden.contains(a.id)) apps.add(a);
        for (AppEntry a : repository.apps(Prefs.SORT_NAME)) if (!hidden.contains(a.id)) apps.add(a);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        TextView title = Ui.text(this, getString(R.string.hide_apps), 24, getColor(R.color.text));
        title.setTypeface(Ui.medium());
        title.setPadding(Ui.dp(this, 28), Ui.dp(this, 22), Ui.dp(this, 28), Ui.dp(this, 14));
        page.addView(title);
        RecyclerView list = new RecyclerView(this);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            @Override public int getItemCount() { return apps.size(); }

            @Override public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int type) {
                Activity c = HideAppsActivity.this;
                LinearLayout row = new LinearLayout(c);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(Ui.dp(c, 28), 0, Ui.dp(c, 28), 0);
                row.setBackground(Ui.ripple(c, 0));
                row.setLayoutParams(new RecyclerView.LayoutParams(-1, Ui.dp(c, 68)));
                row.addView(new ImageView(c), new LinearLayout.LayoutParams(Ui.dp(c, 44), Ui.dp(c, 44)));
                TextView name = Ui.text(c, "", 16.5f, getColor(R.color.text));
                name.setPadding(Ui.dp(c, 16), 0, Ui.dp(c, 16), 0);
                name.setMaxLines(1);
                row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
                ImageView check = new ImageView(c);
                check.setImageResource(R.drawable.ic_check);
                row.addView(check, new LinearLayout.LayoutParams(Ui.dp(c, 26), Ui.dp(c, 26)));
                return new RecyclerView.ViewHolder(row) { };
            }

            @Override public void onBindViewHolder(RecyclerView.ViewHolder h, int position) {
                LinearLayout row = (LinearLayout) h.itemView;
                AppEntry app = apps.get(position);
                repository.icons().into((ImageView) row.getChildAt(0), app);
                ((TextView) row.getChildAt(1)).setText(app.label);
                ImageView check = (ImageView) row.getChildAt(2);
                boolean on = hidden.contains(app.id);
                check.setColorFilter(getColor(on ? R.color.accent : R.color.divider));
                row.setContentDescription(app.label + (on ? ", " + getString(R.string.hidden) : ""));
                row.setOnClickListener(v -> {
                    if (!hidden.remove(app.id)) hidden.add(app.id);
                    prefs.ids(Prefs.HIDDEN, hidden);
                    notifyItemChanged(h.getBindingAdapterPosition());
                });
            }
        });
        page.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(page);
        page.setOnApplyWindowInsetsListener((v, insets) -> {
            Rect r = MainActivity.systemInsets(insets, false);
            v.setPadding(r.left, r.top, r.right, r.bottom);
            return insets;
        });
    }
}
