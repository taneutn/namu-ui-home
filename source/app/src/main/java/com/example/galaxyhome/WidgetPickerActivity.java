package com.example.galaxyhome;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.UserHandle;
import android.os.UserManager;
import android.util.Log;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.text.Collator;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 앱별로 묶은 위젯 목록. 누르면 홈 화면에 추가된다. */
public class WidgetPickerActivity extends SubActivity {
    private static final class Group {
        String name;
        Drawable icon;
        final List<AppWidgetProviderInfo> widgets = new ArrayList<>();
    }

    private final ExecutorService worker = Executors.newFixedThreadPool(2);
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<Group> groups = new ArrayList<>();

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        MainActivity.edgeToEdge(this);
        MainActivity.lightBars(this, getResources().getBoolean(R.bool.light_bars));
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        TextView title = Ui.text(this, getString(R.string.widgets), 28, getColor(R.color.text));
        title.setTypeface(Ui.medium());
        title.setPadding(Ui.dp(this, 28), Ui.dp(this, 24), 0, Ui.dp(this, 14));
        page.addView(title);
        RecyclerView list = new RecyclerView(this);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setClipToPadding(false);
        list.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 24));
        Adapter adapter = new Adapter();
        list.setAdapter(adapter);
        page.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(page);
        page.setOnApplyWindowInsetsListener((v, insets) -> {
            Rect r = MainActivity.systemInsets(insets, false);
            v.setPadding(r.left, r.top, r.right, r.bottom);
            return insets;
        });

        worker.execute(() -> {
            List<Group> found = load();
            main.post(() -> {
                if (isDestroyed()) return;
                groups.addAll(found);
                adapter.notifyDataSetChanged();
                if (found.isEmpty()) title.setText(R.string.no_widgets);
            });
        });
    }

    @Override protected void onDestroy() {
        worker.shutdownNow();
        super.onDestroy();
    }

    private List<Group> load() {
        Map<String, Group> byApp = new TreeMap<>();
        String wanted = getIntent().getStringExtra("package"); // 앱 메뉴에서 열면 그 앱의 위젯만
        PackageManager pm = getPackageManager();
        for (UserHandle user : getSystemService(UserManager.class).getUserProfiles()) {
            try {
                for (AppWidgetProviderInfo info : AppWidgetManager.getInstance(this).getInstalledProvidersForProfile(user)) {
                    if ((info.widgetCategory & AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN) == 0) continue;
                    String app = info.provider.getPackageName();
                    if (wanted != null && !wanted.equals(app)) continue;
                    Group g = byApp.get(app + user);
                    if (g == null) {
                        g = new Group();
                        try {
                            g.name = pm.getApplicationLabel(pm.getApplicationInfo(app, 0)).toString();
                            g.icon = pm.getApplicationIcon(app);
                        } catch (PackageManager.NameNotFoundException e) {
                            g.name = app;
                        }
                        byApp.put(app + user, g);
                    }
                    g.widgets.add(info);
                }
            } catch (RuntimeException e) {
                Log.w("GalaxyHome", "Cannot list widgets", e);
            }
        }
        List<Group> out = new ArrayList<>(byApp.values());
        Collator collator = Collator.getInstance();
        out.sort((a, b) -> collator.compare(a.name, b.name));
        return out;
    }

    private void pick(AppWidgetProviderInfo info) {
        setResult(RESULT_OK, new Intent()
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.getProfile()));
        finish();
    }

    private final class Adapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        @Override public int getItemCount() { return groups.size(); }

        @Override public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int type) {
            LinearLayout card = new LinearLayout(parent.getContext());
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(Ui.round(getColor(R.color.card), Ui.dp(WidgetPickerActivity.this, 26)));
            card.setClipToOutline(true);
            RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(-1, -2);
            lp.bottomMargin = Ui.dp(WidgetPickerActivity.this, 12);
            card.setLayoutParams(lp);
            return new RecyclerView.ViewHolder(card) { };
        }

        @Override public void onBindViewHolder(RecyclerView.ViewHolder h, int position) {
            Activity c = WidgetPickerActivity.this;
            Group g = groups.get(position);
            LinearLayout card = (LinearLayout) h.itemView;
            card.removeAllViews();
            LinearLayout head = new LinearLayout(c);
            head.setGravity(Gravity.CENTER_VERTICAL);
            head.setPadding(Ui.dp(c, 20), Ui.dp(c, 16), Ui.dp(c, 20), Ui.dp(c, 6));
            ImageView icon = new ImageView(c);
            icon.setImageDrawable(g.icon);
            head.addView(icon, new LinearLayout.LayoutParams(Ui.dp(c, 30), Ui.dp(c, 30)));
            TextView name = Ui.text(c, g.name, 16, getColor(R.color.text));
            name.setTypeface(Ui.medium());
            name.setPadding(Ui.dp(c, 12), 0, 0, 0);
            head.addView(name);
            card.addView(head);

            HorizontalScrollView scroller = new HorizontalScrollView(c);
            scroller.setHorizontalScrollBarEnabled(false);
            LinearLayout row = new LinearLayout(c);
            row.setPadding(Ui.dp(c, 12), 0, Ui.dp(c, 12), Ui.dp(c, 12));
            for (AppWidgetProviderInfo info : g.widgets) row.addView(widget(info));
            scroller.addView(row);
            card.addView(scroller);
        }

        private LinearLayout widget(AppWidgetProviderInfo info) {
            Activity c = WidgetPickerActivity.this;
            LinearLayout box = new LinearLayout(c);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setBackground(Ui.ripple(c, Ui.dp(c, 18)));
            int pad = Ui.dp(c, 8);
            box.setPadding(pad, pad, pad, pad);
            FrameLayout frame = new FrameLayout(c);
            frame.setBackground(Ui.round(getColor(R.color.bg), Ui.dp(c, 16)));
            frame.setPadding(pad, pad, pad, pad);
            ImageView preview = new ImageView(c);
            frame.addView(preview, new FrameLayout.LayoutParams(-1, -1));
            box.addView(frame, new LinearLayout.LayoutParams(Ui.dp(c, 170), Ui.dp(c, 120)));
            TextView label = Ui.text(c, info.loadLabel(getPackageManager()), 13.5f, getColor(R.color.text));
            label.setGravity(Gravity.CENTER);
            label.setMaxLines(1);
            label.setPadding(0, Ui.dp(c, 8), 0, 0);
            box.addView(label, new LinearLayout.LayoutParams(Ui.dp(c, 170), -2));
            box.setOnClickListener(v -> pick(info));
            worker.execute(() -> {
                Drawable d = null;
                try {
                    d = info.loadPreviewImage(c, 0);
                    if (d == null) d = info.loadIcon(c, 0);
                } catch (RuntimeException | OutOfMemoryError e) {
                    Log.w("GalaxyHome", "No preview", e);
                }
                Drawable ready = d;
                main.post(() -> preview.setImageDrawable(ready));
            });
            return box;
        }
    }
}
