package com.example.galaxyhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.WallpaperManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ImageDecoder;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.io.InputStream;

/** 홈 화면 설정. 바꾸는 즉시 저장되고, 홈으로 돌아가면 바로 적용된다. */
public class SettingsActivity extends SubActivity {
    static final String PAGE = "page";
    static final int HOME = 0, APPS = 1, WALLPAPER = 2;

    private Prefs prefs;
    private LinearLayout page;
    private TextView defaultSub;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = new Prefs(this);
        MainActivity.edgeToEdge(this);
        MainActivity.lightBars(this, getResources().getBoolean(R.bool.light_bars));

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(16), 0, dp(16), dp(32));
        FrameLayout center = new FrameLayout(this);
        int width = getResources().getConfiguration().screenWidthDp; // 넓은 화면에서는 가운데 640dp만 쓴다
        center.addView(page, new FrameLayout.LayoutParams(width > 680 ? dp(640) : -1, -2, Gravity.CENTER_HORIZONTAL));
        scroll.addView(center);
        setContentView(scroll);
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            Rect r = MainActivity.systemInsets(insets, false);
            v.setPadding(r.left, r.top, r.right, r.bottom);
            return insets;
        });

        ImageView back = new ImageView(this);
        back.setImageResource(R.drawable.ic_back);
        back.setColorFilter(getColor(R.color.text));
        back.setScaleType(ImageView.ScaleType.CENTER);
        back.setBackground(Ui.ripple(this, dp(24)));
        back.setContentDescription(getString(R.string.back));
        back.setOnClickListener(v -> finish());
        int which = getIntent().getIntExtra(PAGE, HOME);
        int titleId = which == APPS ? R.string.apps_settings_title : which == WALLPAPER ? R.string.section_wallpaper : R.string.settings_title;
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView title = Ui.text(this, getString(titleId), 23, getColor(R.color.text));
        title.setTypeface(Ui.medium());
        title.setPadding(dp(8), 0, 0, 0);
        bar.addView(title);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, dp(56));
        bp.topMargin = bp.bottomMargin = dp(10);
        page.addView(bar, bp);

        if (which == APPS) buildApps();
        else if (which == WALLPAPER) buildWallpaper();
        else buildHome();
    }

    private void buildApps() {
        section(R.string.view_mode);
        LinearLayout apps = card();
        apps.addView(directionPicker());
        divider(apps);
        apps.addView(switchRow(R.string.infinite, R.string.infinite_sub, prefs.infinite(), prefs::infinite));
        divider(apps);
        LinearLayout place = row(R.string.search_place, 0);
        place.addView(new Segment(this, R.string.top, R.string.bottom, prefs.searchTop() ? 0 : 1, v -> prefs.searchTop(v == 0)));
        apps.addView(place);
        divider(apps);
        apps.addView(switchRow(R.string.recent_show, R.string.recent_sub, prefs.showRecent(), prefs::showRecent));

        divider(apps);
        apps.addView(gridRow(R.string.apps_grid, Prefs.APPS_COLUMNS, Prefs.APPS_ROWS));
        divider(apps);
        apps.addView(hideRow());

        section(R.string.section_sort);
        LinearLayout sort = card();
        boolean custom = !prefs.text(MainActivity.SLOTS, "").isEmpty(); // 직접 놓은 적이 있을 때만
        View[] checks = new View[custom ? 3 : 2];
        Segment way = new Segment(this, R.string.order_normal, R.string.order_reverse, prefs.reverse() ? 1 : 0, v -> prefs.reverse(v == 1))
                .enable(prefs.sort() != Prefs.SORT_CUSTOM);
        sortChanged = () -> {
            boolean own = prefs.sort() == Prefs.SORT_CUSTOM;
            if (own) {
                prefs.reverse(false);
                way.select(0);
            }
            way.enable(!own);
        };
        sort.addView(choiceRow(R.string.sort_name, Prefs.SORT_NAME, checks));
        divider(sort);
        sort.addView(choiceRow(R.string.sort_install, Prefs.SORT_INSTALL, checks));
        if (custom) {
            divider(sort);
            sort.addView(choiceRow(R.string.sort_custom, Prefs.SORT_CUSTOM, checks));
        }

        divider(sort);
        LinearLayout order = row(R.string.order, R.string.order_sub);
        order.addView(way);
        sort.addView(order);

    }

    private void buildWallpaper() {
        LinearLayout wall = card();
        wall.addView(swatches());
        divider(wall);
        LinearLayout photo = row(R.string.wall_photo, R.string.wall_photo_sub);
        photo.setOnClickListener(v -> pickPhoto());
        wall.addView(photo);
        divider(wall);
        LinearLayout system = row(R.string.wall_system, R.string.wall_system_sub);
        system.setOnClickListener(v -> open(Intent.createChooser(new Intent(Intent.ACTION_SET_WALLPAPER), getString(R.string.wall_system))));
        wall.addView(system);
    }

    /** 지금 버전을 보여주고, 누르면 바로 새 버전을 확인한다. */
    private void updateCard() {
        LinearLayout card = card();
        LinearLayout update = row(R.string.update_check, R.string.update_check);
        TextView sub = update.findViewWithTag("sub");
        accent(sub);
        sub.setText(getString(R.string.update_current, versionName()));
        TextView button = Ui.text(this, getString(R.string.check), 14.5f, 0xFFFFFFFF);
        button.setTypeface(Ui.medium());
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(20), 0, dp(20), 0);
        button.setBackground(Ui.round(getColor(R.color.accent), dp(19)));
        Ui.springy(button);
        button.setOnClickListener(v -> Updater.check(this, prefs, true));
        update.addView(button, new LinearLayout.LayoutParams(-2, dp(38)));
        update.setOnClickListener(v -> Updater.check(this, prefs, true));
        card.addView(update);
        divider(card);
        card.addView(flagRow(R.string.update_auto, R.string.update_auto_sub, Updater.AUTO, true));
        gap();
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return "";
        }
    }

    private void buildHome() {
        updateCard();
        LinearLayout look = card();
        look.addView(new SizePicker(this, prefs.iconStep(), prefs::iconStep));
        divider(look);
        look.addView(flagRow(R.string.home_labels, 0, Prefs.HOME_LABELS, true));

        gap();
        LinearLayout layout = card();
        LinearLayout mode = row(R.string.home_mode, R.string.home_mode_both);
        TextView modeSub = mode.findViewWithTag("sub");
        accent(modeSub);
        modeSub.setText(prefs.flag(Prefs.HOME_ONLY, false) ? R.string.home_mode_only : R.string.home_mode_both);
        mode.setOnClickListener(v -> choose(R.string.home_mode, R.string.home_mode_both, R.string.home_mode_only,
                prefs.flag(Prefs.HOME_ONLY, false) ? 1 : 0, which -> {
                    prefs.flag(Prefs.HOME_ONLY, false, which == 1);
                    modeSub.setText(which == 1 ? R.string.home_mode_only : R.string.home_mode_both);
                }));
        layout.addView(mode);
        divider(layout);
        layout.addView(gridRow(R.string.home_grid, Prefs.HOME_COLUMNS, Prefs.HOME_ROWS));
        divider(layout);
        layout.addView(gridRow(R.string.apps_grid, Prefs.APPS_COLUMNS, Prefs.APPS_ROWS));
        divider(layout);
        layout.addView(flagRow(R.string.wide, 0, Prefs.WIDE, true));
        divider(layout);
        layout.addView(gridRow(R.string.folder_grid, Prefs.FOLDER_COLUMNS, Prefs.FOLDER_ROWS));

        gap();
        LinearLayout home = card();
        home.addView(switchRow(R.string.home_search, 0, prefs.homeSearch(), prefs::homeSearch));
        divider(home);
        home.addView(flagRow(R.string.apps_button, 0, Prefs.APPS_BUTTON, false));
        divider(home);
        home.addView(flagRow(R.string.lock_home, R.string.lock_home_sub, Prefs.LOCKED, false));
        divider(home);
        home.addView(flagRow(R.string.add_new_apps, 0, Prefs.NEW_APPS, false));
        divider(home);
        home.addView(hideRow());
        divider(home);
        home.addView(switchRow(R.string.home_clock, 0, prefs.homeClock(!Ui.tablet(this)), prefs::setHomeClock));
        divider(home);
        LinearLayout wall = row(R.string.change_wallpaper, 0);
        wall.setOnClickListener(v -> open(new Intent(this, SettingsActivity.class).putExtra(PAGE, WALLPAPER)));
        home.addView(wall);

        gap();
        LinearLayout more = card();
        LinearLayout badge = row(R.string.badges, R.string.badge_number);
        badgeSub = badge.findViewWithTag("sub");
        accent(badgeSub);
        badge.setOnClickListener(v -> {
            if (!badgeAccess()) open(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
            else choose(R.string.badges, R.string.badge_number, R.string.badge_dot, prefs.flag(Prefs.BADGE_DOT, false) ? 1 : 0, which -> {
                prefs.flag(Prefs.BADGE_DOT, false, which == 1);
                badgeText();
            });
        });
        Toggle badgeSwitch = new Toggle(this, prefs.flag(Prefs.BADGES, true));
        badgeSwitch.setContentDescription(getString(R.string.badges));
        badgeSwitch.setOnClickListener(v -> {
            badgeSwitch.set(!badgeSwitch.on);
            prefs.flag(Prefs.BADGES, true, badgeSwitch.on);
            if (badgeSwitch.on && !badgeAccess()) open(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
        });
        badge.addView(badgeSwitch, new LinearLayout.LayoutParams(dp(46), dp(26)));
        more.addView(badge);
        divider(more);
        more.addView(flagRow(R.string.pull_down, 0, Prefs.PULL_DOWN, true));
        divider(more);
        more.addView(flagRow(R.string.rotate, 0, Prefs.ROTATE, Ui.tablet(this)));

        gap();
        LinearLayout about = card();
        LinearLayout row = row(R.string.default_home, R.string.default_home_off);
        defaultSub = row.findViewWithTag("sub");
        row.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Settings.ACTION_HOME_SETTINGS), Ui.opening(this));
            } catch (RuntimeException e) {
                Log.w("GalaxyHome", "No home settings", e);
                open(new Intent(Settings.ACTION_SETTINGS));
            }
        });
        about.addView(row);
        divider(about);
        LinearLayout language = row(R.string.language, R.string.language_system);
        String[] names = {getString(R.string.language_system), "한국어", "日本語"};
        TextView languageSub = language.findViewWithTag("sub");
        accent(languageSub);
        languageSub.setText(names[Lang.selected(this)]);
        language.setOnClickListener(v -> Ui.show(dialog(R.string.language).setSingleChoiceItems(names, Lang.selected(this), (d, which) -> {
            d.dismiss();
            Lang.select(this, which);
        }).setNegativeButton(R.string.cancel, null)));
        about.addView(language);
        divider(about);
        LinearLayout version = row(R.string.about, R.string.about);
        TextView versionSub = version.findViewWithTag("sub");
        versionSub.setText(getString(R.string.version, versionName()));
        about.addView(version);
    }

    private TextView badgeSub;

    private boolean badgeAccess() {
        String allowed = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        return allowed != null && allowed.contains(getPackageName() + "/");
    }

    private void badgeText() {
        badgeSub.setText(!badgeAccess() ? R.string.badges_sub : prefs.flag(Prefs.BADGE_DOT, false) ? R.string.badge_dot : R.string.badge_number);
    }

    private void gap() { page.addView(new View(this), new LinearLayout.LayoutParams(1, dp(18))); }

    private void accent(TextView t) { t.setTextColor(getColor(R.color.accent)); }

    private View flagRow(int title, int sub, String key, boolean fallback) {
        return switchRow(title, sub, prefs.flag(key, fallback), v -> prefs.flag(key, fallback, v));
    }

    private View hideRow() {
        LinearLayout hide = row(R.string.hide_apps, 0);
        hide.setOnClickListener(v -> open(new Intent(this, HideAppsActivity.class)));
        return hide;
    }

    private AlertDialog.Builder dialog(int title) {
        boolean light = getResources().getBoolean(R.bool.light_bars);
        return new AlertDialog.Builder(this, light ? android.R.style.Theme_DeviceDefault_Light_Dialog_Alert
                : android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle(title);
    }

    private void choose(int title, int first, int second, int selected, GlassMenu.Choice choice) {
        Ui.show(dialog(title).setSingleChoiceItems(new String[]{getString(first), getString(second)}, selected, (d, which) -> {
            choice.set(which);
            d.dismiss();
        }).setNegativeButton(R.string.cancel, null));
    }

    private String gridText(String columns, String rows) {
        int c = prefs.grid(columns), r = prefs.grid(rows);
        String auto = getString(R.string.auto);
        return c == 0 && r == 0 ? auto : (c == 0 ? auto : c) + " X " + (r == 0 ? auto : r);
    }

    /** "5 X 6"처럼 보여주고, 누르면 가로와 세로 칸 수를 고른다. */
    private View gridRow(int title, String columns, String rows) {
        LinearLayout row = row(title, title);
        TextView sub = row.findViewWithTag("sub");
        accent(sub);
        sub.setText(gridText(columns, rows));
        row.setOnClickListener(v -> {
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(dp(4), dp(8), dp(4), 0);
            gridRows(box, columns, rows);
            Ui.show(dialog(title).setView(box).setPositiveButton(R.string.done, null).setOnDismissListener(d -> sub.setText(gridText(columns, rows))));
        });
        return row;
    }

    @Override protected void onResume() {
        super.onResume();
        if (defaultSub == null) return;
        badgeText();
        boolean on = MainActivity.isDefaultHome(this);
        defaultSub.setText(on ? R.string.default_home_on : R.string.default_home_off);
        defaultSub.setTextColor(getColor(on ? R.color.accent : R.color.text_sub));
    }

    // ---- 바탕화면 ----

    private static final int PICK = 1;
    private static final int[][] GRADIENTS = {
            {0xFF1E3A6E, 0xFF7B6FB5, 0xFFE6A58C}, {0xFF0B1026, 0xFF1F2F66, 0xFF4B6CB7}, {0xFF0F3D3E, 0xFF2C7A7B, 0xFFA7E0C9},
            {0xFFFCE3D4, 0xFFF5B7C8, 0xFFB9A7E8}, {0xFFE9EEF7, 0xFFCBD8EE, 0xFFA9BEE0}, {0xFF2A0F2E, 0xFF8E2D5B, 0xFFF08A5D},
            {0xFF101114, 0xFF1B1D22, 0xFF2A2D34}};

    private View swatches() {
        HorizontalScrollView scroller = new HorizontalScrollView(this);
        scroller.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setPadding(dp(16), dp(18), dp(16), dp(18));
        for (int i = 0; i < GRADIENTS.length; i++) {
            int[] colors = GRADIENTS[i];
            View v = new View(this);
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, colors);
            g.setCornerRadius(dp(16));
            v.setBackground(g);
            v.setContentDescription(getString(R.string.wall_gradient, i + 1));
            v.setOnClickListener(x -> confirm(gradient(colors)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(68), dp(108));
            lp.leftMargin = lp.rightMargin = dp(5);
            row.addView(v, lp);
        }
        scroller.addView(row);
        return scroller;
    }

    private Bitmap gradient(int[] colors) {
        DisplayMetrics m = getResources().getDisplayMetrics();
        int size = Math.min(2560, Math.max(m.widthPixels, m.heightPixels)); // 정사각형이라 회전해도 잘리지 않는다
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.DITHER_FLAG);
        p.setShader(new LinearGradient(0, 0, size, size, colors, null, Shader.TileMode.CLAMP));
        new Canvas(b).drawPaint(p);
        return b;
    }

    private void pickPhoto() {
        Intent intent = Build.VERSION.SDK_INT >= 33 ? new Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*")
                : new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
        try {
            startActivityForResult(intent, PICK, Ui.opening(this));
        } catch (RuntimeException e) {
            toast(R.string.cannot_open);
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != PICK || result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        DisplayMetrics m = getResources().getDisplayMetrics();
        int limit = Math.max(m.widthPixels, m.heightPixels);
        new Thread(() -> {
            Bitmap image = null;
            try {
                image = decode(uri, limit);
            } catch (IOException | RuntimeException | OutOfMemoryError e) {
                Log.w("GalaxyHome", "Cannot read image", e);
            }
            Bitmap ready = image;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (ready == null) toast(R.string.wall_failed);
                else confirm(ready);
            });
        }).start();
    }

    /** 큰 사진도 메모리가 넘치지 않게 화면 크기에 맞춰 줄여 읽는다. */
    private Bitmap decode(Uri uri, int limit) throws IOException {
        if (Build.VERSION.SDK_INT >= 28) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(), uri), (decoder, info, source) -> {
                decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                decoder.setTargetSampleSize(sample(info.getSize().getWidth(), info.getSize().getHeight(), limit));
            });
        }
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        try (InputStream in = getContentResolver().openInputStream(uri)) { BitmapFactory.decodeStream(in, null, o); }
        o.inSampleSize = sample(o.outWidth, o.outHeight, limit);
        o.inJustDecodeBounds = false;
        try (InputStream in = getContentResolver().openInputStream(uri)) { return BitmapFactory.decodeStream(in, null, o); }
    }

    private static int sample(int w, int h, int limit) {
        int s = 1;
        while (Math.min(w, h) / (s * 2) >= limit || Math.max(w, h) / s > 5000) s *= 2;
        return s;
    }

    private void confirm(Bitmap image) {
        ImageView preview = new ImageView(this);
        preview.setImageBitmap(image);
        preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
        FrameLayout box = new FrameLayout(this);
        box.setPadding(dp(24), dp(12), dp(24), 0);
        box.addView(preview, new FrameLayout.LayoutParams(-1, dp(260)));
        boolean light = getResources().getBoolean(R.bool.light_bars);
        Ui.show(new AlertDialog.Builder(this, light ? android.R.style.Theme_DeviceDefault_Light_Dialog_Alert : android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(R.string.wall_confirm).setView(box)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.apply, (d, w) -> apply(image)));
    }

    private void apply(Bitmap image) {
        Context app = getApplicationContext();
        new Thread(() -> {
            boolean ok = false;
            try {
                WallpaperManager.getInstance(app).setBitmap(image, null, true, WallpaperManager.FLAG_SYSTEM);
                ok = true;
            } catch (IOException | RuntimeException e) {
                Log.w("GalaxyHome", "Cannot set wallpaper", e);
            }
            int message = ok ? R.string.wall_done : R.string.wall_failed;
            runOnUiThread(() -> toast(message));
        }).start();
    }

    private void open(Intent intent) {
        try {
            startActivity(intent, Ui.opening(this));
        } catch (RuntimeException e) {
            toast(R.string.cannot_open);
        }
    }

    private void toast(int text) { Toast.makeText(getApplicationContext(), getString(text), Toast.LENGTH_SHORT).show(); }

    private int dp(float v) { return Ui.dp(this, v); }

    private View section(int text) {
        TextView t = Ui.text(this, getString(text), 14, getColor(R.color.text_sub));
        t.setTypeface(Ui.medium());
        t.setPadding(dp(14), dp(20), 0, dp(8));
        page.addView(t);
        return t;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(Ui.round(getColor(R.color.card), dp(26)));
        c.setClipToOutline(true);
        page.addView(c, new LinearLayout.LayoutParams(-1, -2));
        return c;
    }

    private void divider(LinearLayout card) {
        View v = new View(this);
        v.setBackgroundColor(getColor(R.color.divider));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Math.max(1, dp(0.8f)));
        lp.leftMargin = lp.rightMargin = dp(22);
        card.addView(v, lp);
    }

    private LinearLayout row(int title, int sub) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(64));
        row.setPadding(dp(22), dp(12), dp(20), dp(12));
        row.setBackground(Ui.ripple(this, 0));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(Ui.text(this, getString(title), 17, getColor(R.color.text)));
        if (sub != 0) {
            TextView s = Ui.text(this, getString(sub), 13.5f, getColor(R.color.text_sub));
            s.setTag("sub");
            s.setPadding(0, dp(2), 0, 0);
            texts.addView(s);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));
        return row;
    }

    private void gridRows(LinearLayout card, String columns, String rows) {
        LinearLayout c = row(R.string.grid_columns, 0);
        c.addView(new Stepper(this, prefs.grid(columns), Ui.columns(this), v -> prefs.grid(columns, v)));
        card.addView(c);
        divider(card);
        LinearLayout r = row(R.string.grid_rows, 0);
        r.addView(new Stepper(this, prefs.grid(rows), 5, v -> prefs.grid(rows, v)));
        card.addView(r);
    }

    private interface BoolSetter { void set(boolean v); }

    private View switchRow(int title, int sub, boolean value, BoolSetter setter) {
        LinearLayout row = row(title, sub);
        Toggle toggle = new Toggle(this, value);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(46), dp(26));
        lp.leftMargin = dp(16);
        row.addView(toggle, lp);
        row.setOnClickListener(v -> {
            toggle.set(!toggle.on);
            setter.set(toggle.on);
        });
        checkable(row, "android.widget.Switch", () -> toggle.on);
        return row;
    }

    private Runnable sortChanged;

    private View choiceRow(int title, int value, View[] checks) {
        LinearLayout row = row(title, 0);
        ImageView check = new ImageView(this);
        check.setImageResource(R.drawable.ic_check);
        check.setColorFilter(getColor(R.color.accent));
        check.setVisibility(prefs.sort() == value ? View.VISIBLE : View.INVISIBLE);
        checks[value] = check;
        row.addView(check, new LinearLayout.LayoutParams(dp(24), dp(24)));
        row.setOnClickListener(v -> {
            prefs.sort(value);
            sortChanged.run();
            for (int i = 0; i < checks.length; i++) checks[i].setVisibility(i == value ? View.VISIBLE : View.INVISIBLE);
        });
        checkable(row, "android.widget.RadioButton", () -> prefs.sort() == value);
        return row;
    }

    private View directionPicker() {
        LinearLayout box = new LinearLayout(this);
        box.setPadding(dp(12), dp(22), dp(12), dp(18));
        DirectionOption[] options = new DirectionOption[2];
        int[] labels = {R.string.dir_vertical, R.string.dir_horizontal};
        for (int i = 0; i < 2; i++) {
            int value = i;
            LinearLayout column = new LinearLayout(this);
            column.setOrientation(LinearLayout.VERTICAL);
            column.setGravity(Gravity.CENTER_HORIZONTAL);
            column.setPadding(0, dp(4), 0, dp(8));
            column.setBackground(Ui.ripple(this, dp(18)));
            TextView label = Ui.text(this, getString(labels[i]), 15, 0);
            label.setGravity(Gravity.CENTER);
            label.setPadding(0, dp(12), 0, 0);
            options[i] = new DirectionOption(this, i == Prefs.HORIZONTAL, label);
            options[i].select(prefs.direction() == i);
            column.addView(options[i], new LinearLayout.LayoutParams(dp(72), dp(128)));
            column.addView(label, new LinearLayout.LayoutParams(-1, -2));
            column.setOnClickListener(v -> {
                prefs.direction(value);
                for (int k = 0; k < 2; k++) options[k].select(k == value);
            });
            checkable(column, "android.widget.RadioButton", () -> prefs.direction() == value);
            box.addView(column, new LinearLayout.LayoutParams(0, -2, 1));
        }
        return box;
    }

    private interface BoolGetter { boolean get(); }

    private static void checkable(View v, String role, BoolGetter checked) {
        v.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override @SuppressWarnings("deprecation")
            public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(role);
                info.setCheckable(true);
                info.setChecked(checked.get());
            }
        });
    }

    /** 켜고 끄는 스위치. */
    private static final class Toggle extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean on;
        private float at;

        Toggle(Context c, boolean on) {
            super(c);
            this.on = on;
            at = on ? 1 : 0;
        }

        void set(boolean value) {
            on = value;
            android.animation.ValueAnimator a = android.animation.ValueAnimator.ofFloat(at, value ? 1 : 0);
            a.setDuration(Ui.FAST);
            a.setInterpolator(Ui.EASE);
            a.addUpdateListener(v -> { at = (float) v.getAnimatedValue(); invalidate(); });
            a.start();
        }

        @Override protected void onDraw(Canvas c) {
            float h = getHeight(), r = h / 2, pad = Ui.dp(getContext(), 3);
            paint.setColor((int) new android.animation.ArgbEvaluator().evaluate(at,
                    getContext().getColor(R.color.track_off), getContext().getColor(R.color.accent)));
            c.drawRoundRect(0, 0, getWidth(), h, r, r, paint);
            paint.setColor(0xFFFFFFFF);
            c.drawCircle(r + (getWidth() - h) * at, r, r - pad, paint);
        }
    }

    /** 세로 스크롤과 가로 넘기기를 보여주는 작은 휴대폰 그림. */
    private static final class DirectionOption extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final boolean horizontal;
        private final TextView label;
        private boolean selected;

        DirectionOption(Context c, boolean horizontal, TextView label) {
            super(c);
            this.horizontal = horizontal;
            this.label = label;
        }

        void select(boolean value) {
            selected = value;
            label.setTextColor(getContext().getColor(value ? R.color.accent : R.color.text));
            label.setTypeface(value ? Ui.medium() : android.graphics.Typeface.DEFAULT);
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            Context x = getContext();
            float w = getWidth(), h = getHeight(), s = Ui.dp(x, 2), r = Ui.dp(x, 14);
            int color = x.getColor(selected ? R.color.accent : R.color.track_off);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(s);
            paint.setColor(color);
            c.drawRoundRect(s, s, w - s, h - s, r, r, paint);
            paint.setStyle(Paint.Style.FILL);
            float cell = w / 4.6f, icon = cell * 0.62f, left = (w - cell * 3) / 2, top = Ui.dp(x, 16);
            int rows = horizontal ? 5 : 6;
            c.save();
            c.clipRect(s, s, w - s, h - Ui.dp(x, 6));
            for (int i = 0; i < rows * 3; i++) {
                float cx = left + cell * (i % 3) + cell / 2, cy = top + cell * 1.25f * (i / 3) + icon / 2;
                paint.setAlpha(selected ? 170 : 150);
                c.drawRoundRect(cx - icon / 2, cy - icon / 2, cx + icon / 2, cy + icon / 2, icon / 3, icon / 3, paint);
            }
            c.restore();
            paint.setAlpha(255);
            if (horizontal) {
                for (int i = -1; i <= 1; i++) c.drawCircle(w / 2 + i * Ui.dp(x, 7), h - Ui.dp(x, 12), Ui.dp(x, i == -1 ? 2.4f : 1.5f), paint);
            } else {
                c.drawRoundRect(w - Ui.dp(x, 8), h * 0.2f, w - Ui.dp(x, 5.5f), h * 0.45f, s, s, paint);
            }
        }
    }
}
