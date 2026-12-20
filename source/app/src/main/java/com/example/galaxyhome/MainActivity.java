package com.example.galaxyhome;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.ActivityOptions;
import android.app.AlertDialog;
import android.app.WallpaperColors;
import android.app.WallpaperManager;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.UserHandle;
import android.provider.MediaStore;
import android.speech.RecognizerIntent;
import android.util.Log;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedDispatcher;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class MainActivity extends Activity implements AppRepository.Listener, LauncherRoot.Host {
    private static final String TAG = "GalaxyHome";
    private static final String HOME = "home_items";
    private static final String DOCK = "dock_items";

    private static final int PICK_WIDGET = 11, BIND_WIDGET = 12, SETUP_WIDGET = 13, VOICE = 14, WIDGET_HOST = 1024;
    private final Map<Integer, View> widgetViews = new HashMap<>();
    private AppWidgetManager widgets;
    private AppWidgetHost widgetHost;
    private HomeStore store;
    private FolderStore folders, homeFolders;
    private String fromFolder;
    private boolean drawerDrag;
    private AppCell pressedCell, hoverCell;
    private LinearLayout selectBar;
    private java.util.Set<String> dragGroup;
    private TextView deleteZone, ghostCount;
    private boolean overDelete;
    private FolderView folderView;
    private EditOverlay edit;
    private ResizeOverlay resizer;
    private boolean launched = true; // 다시 보일 때 부드럽게 나타나게 할지
    private String language;
    private int pressedPage = -1;
    private String look;
    private HomeItem pressedItem;
    private int pendingWidget = -1;

    private final WallpaperManager.OnColorsChangedListener colorListener = (colors, which) -> {
        if ((which & WallpaperManager.FLAG_SYSTEM) != 0) applyTone(colors);
    };
    private AppRepository repository;
    private Prefs prefs;
    private LauncherRoot root;
    private View scrim;
    private HomeView home;
    private DrawerView drawer;
    private GlassMenu menu;
    private ValueAnimator animator;
    private float progress, dragFrom;
    private boolean resumed, darkText;
    private ImageView ghost;
    private TextView removeZone;
    private boolean fromHome, fromDock, itemDragging, overRemove, canDrop, staleApps;

    @Override protected void attachBaseContext(android.content.Context base) { super.attachBaseContext(Lang.wrap(base)); }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = new Prefs(this);
        Ui.read(prefs);
        look = prefs.look();
        language = prefs.text("language", "");
        AppCell.selected = null;
        repository = AppRepository.get(this);
        store = new HomeStore(prefs, getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE);
        folders = new FolderStore(prefs, FolderStore.DRAWER);
        homeFolders = FolderStore.home(prefs);
        widgets = AppWidgetManager.getInstance(this);
        widgetHost = new AppWidgetHost(this, WIDGET_HOST);
        if (state != null) pendingWidget = state.getInt("widget", -1);
        root = new LauncherRoot(this, this);
        home = new HomeView(this, repository.icons(), new HomeHost());
        drawer = new DrawerView(this, repository.icons(), new DrawerHost());
        scrim = new View(this);
        scrim.setBackgroundColor(0x8C000000);
        root.addView(home, new FrameLayout.LayoutParams(-1, -1));
        edit = new EditOverlay(this, new EditHost());
        root.addView(edit, new FrameLayout.LayoutParams(-1, -1));
        root.addView(scrim, new FrameLayout.LayoutParams(-1, -1));
        root.addView(drawer, new FrameLayout.LayoutParams(-1, -1));
        removeZone = Ui.text(this, getString(R.string.remove_home), 14, 0xFFFFFFFF);
        removeZone.setGravity(Gravity.CENTER);
        removeZone.setPadding(Ui.dp(this, 24), 0, Ui.dp(this, 24), 0);
        removeZone.setVisibility(View.GONE);
        root.addView(removeZone, new FrameLayout.LayoutParams(-2, Ui.dp(this, 48), Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        deleteZone = Ui.text(this, getString(R.string.uninstall_app), 14, 0xFFFFFFFF);
        deleteZone.setGravity(Gravity.CENTER);
        deleteZone.setPadding(Ui.dp(this, 24), 0, Ui.dp(this, 24), 0);
        deleteZone.setVisibility(View.GONE);
        root.addView(deleteZone, new FrameLayout.LayoutParams(-2, Ui.dp(this, 48), Gravity.TOP | Gravity.END));
        ghost = new ImageView(this);
        ghost.setVisibility(View.GONE);
        int big = Math.round(Ui.iconSize(this) * 1.12f);
        root.addView(ghost, new FrameLayout.LayoutParams(big, big, Gravity.TOP | Gravity.START));
        ghostCount = Ui.text(this, "", 12.5f, 0xFFFFFFFF);
        ghostCount.setTypeface(Ui.medium());
        ghostCount.setGravity(Gravity.CENTER);
        ghostCount.setBackground(Ui.round(0xFF3E82F7, Ui.dp(this, 12)));
        ghostCount.setVisibility(View.GONE);
        root.addView(ghostCount, new FrameLayout.LayoutParams(-2, Ui.dp(this, 22), Gravity.TOP | Gravity.START));
        setContentView(root);
        edgeToEdge(this);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            applyInsets(insets);
            return insets;
        });
        if (Build.VERSION.SDK_INT >= 30) {
            root.setWindowInsetsAnimationCallback(new android.view.WindowInsetsAnimation.Callback(
                    android.view.WindowInsetsAnimation.Callback.DISPATCH_MODE_CONTINUE_ON_SUBTREE) {
                @Override public WindowInsets onProgress(WindowInsets insets, List<android.view.WindowInsetsAnimation> running) {
                    for (android.view.WindowInsetsAnimation a : running) {
                        if ((a.getTypeMask() & WindowInsets.Type.ime()) != 0) drawer.followKeyboard(systemInsets(insets, true).bottom);
                    }
                    return insets;
                }
                @Override public void onEnd(android.view.WindowInsetsAnimation a) {
                    if ((a.getTypeMask() & WindowInsets.Type.ime()) != 0) drawer.followKeyboard(-1);
                }
            });
        }
        applyProgress(state != null && state.getBoolean("drawer") ? 1 : 0); // 회전해도 앱스 화면 유지

        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::handleBack);
        }
        WallpaperManager wallpaper = WallpaperManager.getInstance(this);
        if (Build.VERSION.SDK_INT >= 27) {
            wallpaper.addOnColorsChangedListener(colorListener, new Handler(Looper.getMainLooper()));
            try {
                applyTone(wallpaper.getWallpaperColors(WallpaperManager.FLAG_SYSTEM));
            } catch (RuntimeException e) {
                Log.w(TAG, "No wallpaper colors", e);
            }
        }
        if (repository.loaded()) onAppsChanged();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean("drawer", progress > 0.5f);
        out.putInt("widget", pendingWidget);
    }

    @Override protected void onStart() {
        super.onStart();
        if (!language.equals(prefs.text("language", ""))) {
            language = prefs.text("language", "");
            root.post(this::recreate);
        } else if (!look.equals(prefs.look())) rebuild();
        setRequestedOrientation(prefs.flag(Prefs.ROTATE, Ui.tablet(this)) ? ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                : ActivityInfo.SCREEN_ORIENTATION_NOSENSOR);
        repository.attach(this);
        BadgeService.onChange = () -> root.post(() -> redraw(root));
        redraw(root);
        try {
            widgetHost.startListening();
        } catch (RuntimeException e) { // 위젯 데이터가 너무 크면 시스템이 예외를 던진다
            Log.w(TAG, "Widgets unavailable", e);
        }
        if (repository.loaded()) onAppsChanged(); // 설정 화면에서 바뀐 값 반영
    }

    /** 설정에서 모양이 바뀌었을 때. 화면을 껐다 켜지 않고 설정 창 뒤에서 조용히 새로 만든다. */
    private void rebuild() {
        look = prefs.look();
        Ui.read(prefs);
        dismissMenu();
        closeFolder();
        endSelect();
        widgetViews.clear(); // 이전 화면 위젯 뷰 참조 제거 — 재사용 시 addView 크래시 방지
        if (home.editing()) {
            edit.show(false);
            root.setBackgroundColor(Color.TRANSPARENT);
        }
        store = new HomeStore(prefs, getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE);
        homeFolders = FolderStore.home(prefs);
        int at = root.indexOfChild(home);
        root.removeView(home);
        home = new HomeView(this, repository.icons(), new HomeHost());
        root.addView(home, at, new FrameLayout.LayoutParams(-1, -1));
        at = root.indexOfChild(drawer);
        root.removeView(drawer);
        drawer = new DrawerView(this, repository.icons(), new DrawerHost());
        root.addView(drawer, at, new FrameLayout.LayoutParams(-1, -1));
        home.tone(darkText);
        applyProgress(progress > 0.5f ? 1 : 0);
        WindowInsets insets = root.getRootWindowInsets();
        if (insets != null) applyInsets(insets);
    }

    @Override protected void onStop() {
        super.onStop();
        launched = true;
        repository.detach(this);
        BadgeService.onChange = null;
        widgetHost.stopListening();
        dismissMenu();
        if (itemDragging) itemDrop(true);
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        if (launched) welcome();
        launched = false;
        Updater.checkQuietly(this, prefs);
    }

    /** 앱, 설정, 잠금 화면 어디에서 돌아와도 똑같이 다가오듯 나타난다. */
    private void welcome() {
        View v = progress > 0.5f ? drawer : home;
        v.animate().cancel();
        v.setScaleX(0.92f);
        v.setScaleY(0.92f);
        v.setAlpha(0.2f);
        v.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(Ui.SLOW).setInterpolator(Ui.EASE).start();
    }

    @Override protected void onPause() {
        super.onPause();
        resumed = false;
    }

    @Override protected void onDestroy() {
        if (animator != null) animator.cancel();
        dismissMenu();
        if (Build.VERSION.SDK_INT >= 27) WallpaperManager.getInstance(this).removeOnColorsChangedListener(colorListener);
        super.onDestroy();
    }

    /** 홈 버튼을 누르면 앱스 화면을 닫고 첫 페이지로 간다. */
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        dismissMenu();
        closeFolder();
        edit(false);
        if (progress > 0) settle(false, resumed ? Ui.SLOW : 0);
        home.firstPage(resumed);
    }

    @SuppressLint("GestureBackNavigation")
    @Override public void onBackPressed() { handleBack(); } // Android 12 이하

    private void handleBack() {
        if (AppCell.selected != null) endSelect();
        else if (resizer != null) dismissMenu();
        else if (home.editing()) edit(false);
        else if (folderView != null) closeFolder();
        else if (drawer.searching()) drawer.closeSearch();
        else if (progress > 0) settle(false, Ui.SLOW);
        else if (!isDefaultHome(this)) moveTaskToBack(true);
    }

    static boolean isDefaultHome(Activity a) {
        ResolveInfo r = a.getPackageManager().resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY);
        return r != null && r.activityInfo != null && a.getPackageName().equals(r.activityInfo.packageName);
    }

    @SuppressWarnings("deprecation")
    static void edgeToEdge(Activity a) {
        if (Build.VERSION.SDK_INT >= 30) {
            a.getWindow().setDecorFitsSystemWindows(false);
        } else {
            a.getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
        if (Build.VERSION.SDK_INT >= 29) a.getWindow().setNavigationBarContrastEnforced(false);
    }

    @SuppressWarnings("deprecation")
    static void lightBars(Activity a, boolean light) {
        View decor = a.getWindow().getDecorView();
        int flags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        int now = decor.getSystemUiVisibility(), next = light ? now | flags : now & ~flags;
        if (now != next) decor.setSystemUiVisibility(next);
    }

    @SuppressWarnings("deprecation")
    static Rect systemInsets(WindowInsets w, boolean withKeyboard) {
        if (Build.VERSION.SDK_INT >= 30) {
            int types = WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout();
            Insets i = w.getInsets(withKeyboard ? types | WindowInsets.Type.ime() : types);
            return new Rect(i.left, i.top, i.right, i.bottom);
        }
        return new Rect(w.getSystemWindowInsetLeft(), w.getSystemWindowInsetTop(), w.getSystemWindowInsetRight(),
                withKeyboard ? w.getSystemWindowInsetBottom() : w.getStableInsetBottom());
    }

    private void applyInsets(WindowInsets insets) {
        Rect bars = systemInsets(insets, false), all = systemInsets(insets, true);
        int side = Ui.homeSide(this);
        home.side(side);
        edit.place(bars.top, bars.bottom, root.getWidth() > 0 ? root.getWidth() : getResources().getDisplayMetrics().widthPixels);
        home.setPadding(bars.left, bars.top + Ui.dp(this, 10), bars.right, bars.bottom);
        drawer.setPadding(bars.left, 0, bars.right, 0);
        drawer.insets(bars.top, bars.bottom, all.bottom);
        if (folderView != null) folderView.keyboard(all.bottom > bars.bottom + Ui.dp(this, 60));
        ((FrameLayout.LayoutParams) removeZone.getLayoutParams()).topMargin = bars.top + Ui.dp(this, 14);
        ((FrameLayout.LayoutParams) deleteZone.getLayoutParams()).topMargin = bars.top + Ui.dp(this, 14);
        removeZone.requestLayout();
        deleteZone.requestLayout();
    }

    // ---- 앱 목록 ----

    @Override public void onAppsChanged() {
        if (itemDragging) { // 끌기가 끝난 뒤 반영한다
            staleApps = true;
            return;
        }
        List<AppEntry> apps = visible(Prefs.SORT_NAME);
        if (!apps.isEmpty()) seed(apps);
        Map<String, AppEntry> byId = new HashMap<>();
        for (AppEntry app : apps) byId.put(app.id, app);
        for (FolderStore.Folder f : homeFolders.folders) {
            List<AppEntry> members = members(f, byId);
            if (!members.isEmpty()) byId.put(HomeItem.FOLDER + f.id, new AppEntry(f, members));
        }
        noticeNewApps(byId);
        home.show(homeItems(byId), store.pages(), store.main(), resolve(DOCK, byId), prefs.homeSearch(), prefs.homeClock(!Ui.tablet(this)),
                prefs.grid(Prefs.HOME_COLUMNS), prefs.grid(Prefs.HOME_ROWS));
        List<AppEntry> sorted = visible(prefs.sort());
        if (prefs.reverse()) Collections.reverse(sorted);
        Map<String, AppEntry> top = new java.util.LinkedHashMap<>(); // 폴더와, 폴더에 들지 않은 앱
        Set<String> inFolder = new HashSet<>();
        List<AppEntry> boxes = new ArrayList<>();
        for (FolderStore.Folder f : folders.folders) {
            List<AppEntry> members = members(f, byId);
            if (members.isEmpty()) continue;
            inFolder.addAll(f.apps);
            boxes.add(new AppEntry(f, members));
        }
        boxes.sort((a, b) -> a.label.compareToIgnoreCase(b.label));
        for (AppEntry box : boxes) top.put(slotKey(box), box);
        for (AppEntry app : sorted) if (!inFolder.contains(app.id)) top.put(app.id, app);

        drawerKeys = new ArrayList<>();
        List<AppEntry> shown = new ArrayList<>();
        if (prefs.sort() == Prefs.SORT_CUSTOM) { // 저장된 자리 그대로. 없어진 것의 자리는 빈칸으로 남는다
            for (String key : prefs.text(SLOTS, "").split("\n")) {
                if (key.isEmpty()) continue;
                drawerKeys.add(key);
                shown.add(top.remove(key));
            }
            while (!shown.isEmpty() && shown.get(shown.size() - 1) == null) {
                shown.remove(shown.size() - 1);
                drawerKeys.remove(drawerKeys.size() - 1);
            }
        }
        for (Map.Entry<String, AppEntry> e : top.entrySet()) { // 새로 설치된 앱은 맨 뒤에
            drawerKeys.add(e.getKey());
            shown.add(e.getValue());
        }
        drawerShown = shown;
        drawer.show(shown, sorted,
                prefs.showRecent() ? resolve("recent_items", byId) : new ArrayList<>(), prefs);
    }

    // ---- 앱스 화면의 자리 ----

    static final String SLOTS = "drawer_slots", GAP = "-";
    private List<String> drawerKeys = new ArrayList<>();
    private List<AppEntry> drawerShown = new ArrayList<>();

    private static String slotKey(AppEntry app) { return app.isFolder() ? HomeItem.FOLDER + app.folderId : app.id; }

    private void saveSlots(List<String> keys) {
        prefs.putAll(SLOTS, String.join("\n", keys));
        prefs.sort(Prefs.SORT_CUSTOM);
        prefs.reverse(false);
    }

    /** 끌어온 것을 이 자리에 놓는다. 비어 있으면 거기만 채우고, 아니면 사이에 끼운다. */
    private void placeInDrawer(String key, int to) {
        if (to < 0) return;
        List<String> keys = new ArrayList<>(drawerKeys);
        while (keys.size() <= to) keys.add(GAP);
        boolean free = to >= drawerShown.size() || drawerShown.get(to) == null;
        int from = keys.indexOf(key);
        if (from == to) return;
        if (free) {
            if (from >= 0) keys.set(from, GAP);
            keys.set(to, key);
        } else if (from >= 0) {
            keys.remove(from);
            keys.add(to, key);
        } else {
            for (int i = to; i < keys.size(); i++) { // 뒤쪽 첫 빈칸까지만 밀어낸다
                if (i < drawerShown.size() && drawerShown.get(i) != null) continue;
                keys.remove(i);
                break;
            }
            keys.add(to, key);
        }
        saveSlots(keys);
    }

    /** 앱들을 폴더 하나로 합친 자리. 첫 번째 자리에 폴더가 생기고 나머지는 빈칸이 된다. */
    private void folderTakes(String folderKey, List<String> apps) {
        List<String> keys = new ArrayList<>(drawerKeys);
        boolean placed = keys.contains(folderKey);
        for (String app : apps) {
            int at = keys.indexOf(app);
            if (at < 0) continue;
            keys.set(at, placed ? GAP : folderKey);
            placed = true;
        }
        saveSlots(keys);
    }

    /** 자동 정렬: 순서는 그대로 두고 빈칸만 채운다. */
    private void tidyDrawer() {
        List<String> keys = new ArrayList<>();
        for (int i = 0; i < drawerKeys.size(); i++) if (drawerShown.get(i) != null) keys.add(drawerKeys.get(i));
        boolean gaps = keys.size() != drawerKeys.size();
        if (gaps) {
            saveSlots(keys);
            onAppsChanged();
        }
        Toast.makeText(this, gaps ? R.string.tidy_done : R.string.tidy_none, Toast.LENGTH_SHORT).show();
    }

    /** 숨긴 앱을 뺀 목록. */
    private List<AppEntry> visible(int sort) {
        Set<String> hidden = new HashSet<>(prefs.ids(Prefs.HIDDEN));
        List<AppEntry> out = new ArrayList<>();
        for (AppEntry app : repository.apps(sort)) if (!hidden.contains(app.id)) out.add(app);
        return out;
    }

    private List<HomeItem> homeItems(Map<String, AppEntry> byId) {
        List<HomeItem> items = store.load(byId);
        if (!prefs.flag(Prefs.HOME_ONLY, false)) return items;
        Set<String> placed = new HashSet<>(prefs.ids(DOCK)); // 홈 화면만 쓸 때는 모든 앱이 홈에 있어야 한다
        for (HomeItem i : items) placed.add(i.key);
        for (HomeItem i : items) { // 실제로 놓여 있는 폴더에 든 앱만 센다
            FolderStore.Folder f = i.isFolder() ? homeFolders.byId(i.folderId()) : null;
            if (f != null) placed.addAll(f.apps);
        }
        for (AppEntry app : visible(Prefs.SORT_NAME)) if (!placed.contains(app.id)) items.add(HomeItem.of(app));
        return items;
    }

    /** 지난번에 없던 앱을 찾아, 설정이 켜져 있으면 홈 화면에 놓는다. */
    private void noticeNewApps(Map<String, AppEntry> byId) {
        if (byId.isEmpty()) return;
        List<String> known = prefs.ids("known_apps"), now = new ArrayList<>();
        for (AppEntry app : repository.apps(Prefs.SORT_NAME)) now.add(app.id);
        List<String> fresh = new ArrayList<>(now);
        fresh.removeAll(new HashSet<>(known));
        if (fresh.isEmpty() && known.size() == now.size()) return;
        prefs.ids("known_apps", now);
        if (known.isEmpty() || fresh.isEmpty() || !prefs.flag(Prefs.NEW_APPS, false) || prefs.flag(Prefs.HOME_ONLY, false)) return;
        List<HomeItem> items = store.load(byId);
        for (String id : fresh) {
            boolean there = false;
            for (HomeItem i : items) there |= i.key.equals(id);
            if (!there && byId.containsKey(id)) items.add(HomeItem.of(byId.get(id)));
        }
        store.save(items, store.pages(), store.main());
    }

    private static List<AppEntry> members(FolderStore.Folder f, Map<String, AppEntry> byId) {
        List<AppEntry> out = new ArrayList<>();
        for (String id : f.apps) if (byId.containsKey(id)) out.add(byId.get(id));
        return out;
    }

    private List<AppEntry> resolve(String key, Map<String, AppEntry> byId) {
        List<AppEntry> out = new ArrayList<>();
        for (String id : prefs.ids(key)) if (byId.containsKey(id)) out.add(byId.get(id));
        return out;
    }

    /** 첫 실행: 이전 버전의 즐겨찾기를 옮기고, 독을 전화·메시지·인터넷·카메라로 채운다. */
    private void seed(List<AppEntry> apps) {
        if (!prefs.has(HOME)) {
            Set<String> old = new HashSet<>(prefs.legacyFavorites());
            List<String> ids = new ArrayList<>();
            for (AppEntry app : apps) if (old.remove(app.packageName)) ids.add(app.id);
            prefs.ids(HOME, ids);
        }
        if (!prefs.has(DOCK)) {
            Intent[] intents = {
                    new Intent(Intent.ACTION_DIAL),
                    new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")),
                    new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).addCategory(Intent.CATEGORY_BROWSABLE),
                    new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)};
            List<String> ids = new ArrayList<>();
            for (Intent intent : intents) {
                String id = findHandler(intent, apps);
                if (id != null && !ids.contains(id)) ids.add(id);
            }
            prefs.ids(DOCK, ids);
        }
    }

    private String findHandler(Intent intent, List<AppEntry> apps) {
        List<ResolveInfo> found = new ArrayList<>();
        ResolveInfo preferred = getPackageManager().resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY);
        if (preferred != null) found.add(preferred);
        found.addAll(getPackageManager().queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY));
        for (ResolveInfo r : found) {
            for (AppEntry app : apps) if (app.packageName.equals(r.activityInfo.packageName)) return app.id;
        }
        return null;
    }

    private void toggle(String key, AppEntry app) {
        List<String> ids = prefs.ids(key);
        if (!ids.remove(app.id)) ids.add(app.id);
        prefs.ids(key, ids);
        onAppsChanged();
    }

    private static void redraw(View v) {
        if (v instanceof AppCell) v.invalidate();
        else if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) redraw(((ViewGroup) v).getChildAt(i));
    }

    // ---- 폴더 ----

    private FolderStore.Folder folderOf(String id) {
        FolderStore.Folder f = folders.byId(id);
        return f != null ? f : homeFolders.byId(id);
    }

    private void openFolder(String id, boolean rename, View from) {
        openFolder(id, rename, from == null ? null : boundsOf(from));
    }

    private void openFolder(String id, boolean rename, Rect from) {
        closeFolder();
        FolderStore.Folder f = folderOf(id);
        if (f == null) return;
        Map<String, AppEntry> byId = new HashMap<>();
        for (AppEntry app : visible(Prefs.SORT_NAME)) byId.put(app.id, app);
        drawer.hideKeyboard();
        folderView = new FolderView(this, f, members(f, byId), repository.icons(), new FolderHost(), rename,
                prefs.grid(Prefs.FOLDER_COLUMNS), prefs.grid(Prefs.FOLDER_ROWS), progress > 0.5f);
        root.addView(folderView, root.indexOfChild(removeZone), new FrameLayout.LayoutParams(-1, -1));
        folderView.openFrom(from);
        openId = id;
        soften(true);
    }

    private String openId;

    /** 폴더가 열린 동안 뒤의 아이콘들을 흐리게 해서 밝은 유리창처럼 보이게 한다. */
    private void soften(boolean on) {
        if (Build.VERSION.SDK_INT < 31) return;
        float r = Ui.dp(this, 14);
        android.graphics.RenderEffect blur = on ? android.graphics.RenderEffect.createBlurEffect(r, r, android.graphics.Shader.TileMode.DECAL) : null;
        home.setRenderEffect(blur);
        drawer.setRenderEffect(blur);
    }

    private void closeFolder() {
        if (folderView == null) return;
        drawer.hideKeyboard();
        FolderView closing = folderView;
        folderView = null;
        openId = null;
        soften(false);
        closing.close(() -> root.removeView(closing));
        onAppsChanged();
    }

    private final class FolderHost implements FolderView.Host {
        @Override public void open(AppEntry app, View icon) { launch(app, icon); }
        @Override public void menu(AppEntry app, AppCell cell) { appMenu(app, cell); }
        @Override public void closeFolder() { MainActivity.this.closeFolder(); }
        @Override public void folderEdited() {
            folders.save();
            homeFolders.save();
        }
        @Override public void addApps(FolderStore.Folder folder) { pickApps(folder); }
    }

    /** 폴더 안의 + 버튼: 넣을 앱을 여러 개 고른다. */
    private void pickApps(FolderStore.Folder folder) {
        List<AppEntry> choices = new ArrayList<>();
        for (AppEntry app : visible(Prefs.SORT_NAME)) if (!folder.apps.contains(app.id)) choices.add(app);
        String[] names = new String[choices.size()];
        for (int i = 0; i < names.length; i++) names[i] = choices.get(i).label;
        boolean[] on = new boolean[names.length];
        boolean light = getResources().getBoolean(R.bool.light_bars);
        Ui.show(new AlertDialog.Builder(this, light ? android.R.style.Theme_DeviceDefault_Light_Dialog_Alert : android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(R.string.add_apps)
                .setMultiChoiceItems(names, on, (d, which, checked) -> on[which] = checked)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.done, (d, w) -> {
                    boolean onHome = homeFolders.byId(folder.id) != null;
                    List<String> picked = new ArrayList<>();
                    for (int i = 0; i < on.length; i++) if (on[i]) picked.add(choices.get(i).id);
                    if (!onHome && !picked.isEmpty()) folderTakes(HomeItem.FOLDER + folder.id, picked);
                    for (int i = 0; i < on.length; i++) {
                        if (!on[i]) continue;
                        (onHome ? homeFolders : folders).move(choices.get(i).id, folder);
                        if (onHome) home.remove(choices.get(i).id);
                    }
                    pruneHomeFolders();
                    onAppsChanged();
                    if (folderView == null || !folder.id.equals(openId)) {
                        openFolder(folder.id, false, (Rect) null);
                        return;
                    }
                    Map<String, AppEntry> byId = new HashMap<>(); // 열린 창을 그대로 두고 늘린다
                    for (AppEntry app : visible(Prefs.SORT_NAME)) byId.put(app.id, app);
                    folderView.refresh(members(folder, byId));
                }));
    }

    private void pruneHomeFolders() { home.removeFolders(id -> homeFolders.byId(id) == null); }

    /** 홈 화면에서 앱을 다른 앱이나 폴더 위에 놓았을 때. */
    private void mergeOnHome(String onto, AppEntry app) {
        HomeItem target = home.find(onto);
        if (target == null || target.app == null) return;
        if (target.app.isFolder()) {
            homeFolders.move(app.id, homeFolders.byId(target.app.folderId));
        } else {
            FolderStore.Folder f = homeFolders.create("");
            f.apps.add(target.app.id);
            homeFolders.move(app.id, f);
            Rect spot = home.boundsOf(target);
            home.replace(onto, new HomeItem(HomeItem.FOLDER + f.id));
            root.postDelayed(() -> openFolder(f.id, false, spot), 260);
        }
        pruneHomeFolders();
        onAppsChanged();
    }

    private void mergeInDrawer(AppCell onto, AppEntry app) {
        AppEntry target = onto.app;
        if (target.isFolder()) {
            folderTakes(slotKey(target), Collections.singletonList(app.id));
            folders.move(app.id, folders.byId(target.folderId));
            onAppsChanged();
            return;
        }
        FolderStore.Folder f = folders.create("");
        folderTakes(HomeItem.FOLDER + f.id, java.util.Arrays.asList(target.id, app.id)); // 합친 자리에 생긴다
        folders.move(target.id, f);
        folders.move(app.id, f);
        Rect spot = boundsOf(onto.icon);
        onAppsChanged();
        root.postDelayed(() -> openFolder(f.id, false, spot), 260);
    }

    // ---- 여러 앱 선택 ----

    private void beginSelect(AppEntry first) {
        AppCell.selected = new java.util.LinkedHashSet<>();
        AppCell.selected.add(first.id);
        selectBar = new LinearLayout(this);
        selectBar.setGravity(Gravity.CENTER_VERTICAL);
        selectBar.setPadding(Ui.dp(this, 6), 0, Ui.dp(this, 6), 0);
        selectBar.setBackground(Ui.round(0xF226282E, Ui.dp(this, 25)));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, Ui.dp(this, 50), Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        lp.topMargin = ((FrameLayout.LayoutParams) removeZone.getLayoutParams()).topMargin;
        root.addView(selectBar, root.indexOfChild(removeZone), lp);
        fillSelectBar();
        redraw(root);
    }

    private void fillSelectBar() {
        selectBar.removeAllViews();
        barButton(getString(R.string.cancel), this::endSelect);
        TextView count = Ui.text(this, getString(R.string.selected_count, AppCell.selected.size()), 14.5f, 0xFFFFFFFF);
        count.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 10), 0);
        selectBar.addView(count);
        barButton(getString(R.string.make_folder), () -> {
            List<String> ids = new ArrayList<>(AppCell.selected);
            endSelect();
            if (ids.isEmpty()) return;
            if (progress > 0.5f) { // 앱스 화면에서 골랐으면 앱스 화면 폴더로
                FolderStore.Folder f = folders.create("");
                folderTakes(HomeItem.FOLDER + f.id, ids);
                for (String id : ids) folders.move(id, f);
                closeFolder();
                onAppsChanged();
                openFolder(f.id, false, (Rect) null);
            } else groupSelected(ids); // 홈 화면에서 골랐으면 홈 폴더로
        });
        if (prefs.flag(Prefs.LOCKED, false) || prefs.flag(Prefs.HOME_ONLY, false)) return;
        if (progress > 0.5f) {
            barButton(getString(R.string.add_home), () -> {
                List<String> ids = new ArrayList<>(AppCell.selected);
                endSelect();
                for (AppEntry app : visible(Prefs.SORT_NAME)) if (ids.contains(app.id) && !home.has(app.id)) home.add(HomeItem.of(app));
                settle(false, Ui.SLOW);
            });
        } else {
            barButton(getString(R.string.remove_home), () -> removeSelected(new ArrayList<>(AppCell.selected)));
        }
    }

    private void barButton(String text, Runnable action) {
        TextView t = Ui.springy(Ui.text(this, text, 14.5f, 0xFF8DB8FF));
        t.setTypeface(Ui.medium());
        t.setGravity(Gravity.CENTER);
        t.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 14), 0);
        t.setOnClickListener(v -> action.run());
        selectBar.addView(t, new LinearLayout.LayoutParams(-2, -1));
    }

    private void endSelect() {
        if (AppCell.selected == null) return;
        AppCell.selected = null;
        if (selectBar != null) root.removeView(selectBar);
        selectBar = null;
        redraw(root);
        if (home.editing()) edit.topVisible(true); // 편집 모드에서 고르던 것이면 위쪽 버튼을 되살린다
    }

    private void folderMenu(AppEntry folder, AppCell cell) {
        dismissMenu();
        if (homeFolders.byId(folder.folderId) != null) {
            boolean locked = prefs.flag(Prefs.LOCKED, false);
            GlassMenu m = new GlassMenu(this).button(R.drawable.ic_palette, R.string.edit_folder, () -> openFolder(folder.folderId, true, cell.icon));
            if (!locked && !prefs.flag(Prefs.HOME_ONLY, false)) m.button(R.drawable.ic_delete, R.string.remove_home, () -> {
                homeFolders.folders.removeIf(f -> f.id.equals(folder.folderId));
                homeFolders.save();
                pruneHomeFolders();
            });
            if (!locked) m.button(R.drawable.ic_remove, R.string.ungroup, () -> {
                home.scatter(HomeItem.FOLDER + folder.folderId, folder.members);
                homeFolders.folders.removeIf(f -> f.id.equals(folder.folderId));
                homeFolders.save();
                onAppsChanged();
            });
            menu = m.show(root, boundsOf(cell.icon));
            if (!locked) grab(folder, cell);
            return;
        }
        menu = new GlassMenu(this)
                .button(R.drawable.ic_palette, R.string.edit_folder, () -> openFolder(folder.folderId, true, cell.icon))
                .button(R.drawable.ic_remove, R.string.ungroup, () -> {
                    List<String> keys = new ArrayList<>(drawerKeys);
                    int at = keys.indexOf(slotKey(folder));
                    if (at >= 0) keys.set(at, folder.members.get(0).id); // 첫 앱이 폴더 자리를 이어받는다
                    if (at >= 0) saveSlots(keys);
                    folders.folders.removeIf(f -> f.id.equals(folder.folderId));
                    folders.save();
                    onAppsChanged();
                })
                .show(root, boundsOf(cell.icon));
        grab(folder, cell);
    }

    private void launch(AppEntry app, View from) {
        if (app.isFolder()) {
            openFolder(app.folderId, false, from);
            return;
        }
        if (AppCell.selected != null) { // 선택 중에는 열지 않고 고른다
            if (!AppCell.selected.remove(app.id)) AppCell.selected.add(app.id);
            fillSelectBar();
            redraw(root);
            return;
        }
        Rect r = boundsOf(from);
        try {
            Bundle options = ActivityOptions.makeClipRevealAnimation(from, 0, 0, from.getWidth(), from.getHeight()).toBundle();
            getSystemService(LauncherApps.class).startMainActivity(app.component, app.user, r, options);
            prefs.opened(app.id);
            launched = true;
        } catch (RuntimeException e) { // 방금 삭제됐거나 사용 중지된 앱
            Log.w(TAG, "Cannot open " + app.id, e);
            Toast.makeText(this, R.string.cannot_open, Toast.LENGTH_SHORT).show();
        }
    }

    private void start(Intent intent) {
        try {
            startActivity(intent, Ui.opening(this));
        } catch (RuntimeException e) {
            Log.w(TAG, "Cannot start " + intent, e);
            Toast.makeText(this, R.string.cannot_open, Toast.LENGTH_SHORT).show();
        }
    }

    // ---- 메뉴 ----

    private Rect boundsOf(View v) {
        // 목록이 갱신되며 뷰가 화면에서 떨어져 나간 직후에도 안전하도록 창 좌표로 계산한다.
        int[] at = new int[2];
        v.getLocationInWindow(at);
        return new Rect(at[0], at[1], at[0] + v.getWidth(), at[1] + v.getHeight());
    }

    private void dismissMenu() {
        if (menu != null) menu.dismiss();
        menu = null;
        if (resizer != null) {
            root.removeView(resizer);
            home.resizing(false);
        }
        resizer = null;
    }

    private void appInfo(ComponentName component, UserHandle user) {
        try {
            getSystemService(LauncherApps.class).startAppDetailsActivity(component, user, null, null);
        } catch (RuntimeException e) {
            Toast.makeText(this, R.string.cannot_open, Toast.LENGTH_SHORT).show();
        }
    }

    private void appMenu(AppEntry app, AppCell cell) {
        if (app.isFolder()) {
            folderMenu(app, cell);
            return;
        }
        if (AppCell.selected != null && AppCell.selected.contains(app.id) && openId == null) { // 고른 앱 중 하나를 길게 눌렀으면 함께 끈다
            startGroupDrag(app, cell);
            return;
        }
        dismissMenu();
        drawer.hideKeyboard();
        boolean onHome = home.has(app.id), onDock = prefs.ids(DOCK).contains(app.id);
        boolean locked = prefs.flag(Prefs.LOCKED, false), only = prefs.flag(Prefs.HOME_ONLY, false);
        boolean inDrawer = progress > 0.5f, inDock = !inDrawer && openId == null && !(cell.getTag() instanceof HomeItem);
        GlassMenu m = new GlassMenu(this).title(app.label, () -> appInfo(app.component, app.user));
        addShortcuts(m, app);
        if (AppCell.selected == null && openId == null && !inDock) m.button(R.drawable.ic_select, R.string.select, () -> beginSelect(app));
        if (openId != null) {
            FolderStore owner = folders.byId(openId) != null ? folders : homeFolders;
            if (owner == folders || !locked) m.button(R.drawable.ic_remove, R.string.leave_folder, () -> {
                owner.move(app.id, null);
                closeFolder();
                if (owner == homeFolders) {
                    pruneHomeFolders();
                    if (!home.has(app.id)) home.add(HomeItem.of(app));
                }
                onAppsChanged();
            });
        } else if (inDock) {
            if (!locked) m.button(R.drawable.ic_remove, R.string.remove_dock, () -> toggle(DOCK, app));
        }
        if (!locked && !only && !inDock && (openId == null || inDrawer)) {
            m.button(onHome ? R.drawable.ic_remove : R.drawable.ic_add, onHome ? R.string.remove_home : R.string.add_home, () -> {
                if (onHome) home.remove(app.id);
                else home.add(HomeItem.of(app));
            });
        }
        if (!app.system) {
            m.button(R.drawable.ic_delete, R.string.uninstall_app, () -> start(
                    new Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.packageName, null))
                            .putExtra(Intent.EXTRA_USER, app.user)));
        }
        if (!locked && hasWidgets(app)) m.button(R.drawable.ic_widget, R.string.widgets, () -> {
            closeFolder();
            if (progress > 0) settle(false, Ui.SLOW);
            request(new Intent(this, WidgetPickerActivity.class).putExtra("package", app.packageName), PICK_WIDGET);
        });
        menu = m.show(root, boundsOf(cell.icon));
        if (!locked || inDrawer) grab(app, cell);
    }

    /** 이어서 손가락을 움직이면 끌기가 시작되도록 준비한다. */
    private void grab(AppEntry app, AppCell cell) {
        pressedPage = -1;
        pressedCell = cell;
        pressedItem = cell.getTag() instanceof HomeItem ? (HomeItem) cell.getTag() : HomeItem.of(app);
        fromFolder = openId;
        fromHome = progress < 0.5f && cell.getTag() instanceof HomeItem;
        fromDock = progress < 0.5f && openId == null && !(cell.getTag() instanceof HomeItem);
        ghost.setImageDrawable(cell.icon.getDrawable());
        int big = Math.round(cell.icon.getWidth() * 1.12f);
        ghostSize(big, big);
        root.armItemDrag();
    }

    /** 고른 앱들 중 하나를 길게 눌렀을 때: 모두 함께 끌 준비를 한다. */
    private void startGroupDrag(AppEntry app, AppCell cell) {
        dismissMenu();
        drawer.hideKeyboard();
        dragGroup = new java.util.LinkedHashSet<>(AppCell.selected);
        if (!dragGroup.contains(app.id)) dragGroup.add(app.id);
        grab(app, cell);
        root.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
    }

    private boolean hasWidgets(AppEntry app) {
        try {
            return !widgets.getInstalledProvidersForPackage(app.packageName, app.user).isEmpty();
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** 앱이 제공하는 바로가기. 기본 홈 앱일 때만 시스템이 알려준다. */
    private void addShortcuts(GlassMenu m, AppEntry app) {
        LauncherApps apps = getSystemService(LauncherApps.class);
        try {
            if (!apps.hasShortcutHostPermission()) return;
            List<android.content.pm.ShortcutInfo> found = apps.getShortcuts(new LauncherApps.ShortcutQuery()
                    .setPackage(app.packageName).setActivity(app.component)
                    .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC | LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST), app.user);
            if (found == null) return;
            found = new ArrayList<>(found);
            found.sort((a, b) -> a.isDeclaredInManifest() != b.isDeclaredInManifest() ? (a.isDeclaredInManifest() ? -1 : 1) : a.getRank() - b.getRank());
            int shown = 0;
            for (android.content.pm.ShortcutInfo s : found) {
                if (!s.isEnabled() || s.getShortLabel() == null || shown++ >= 4) continue;
                m.shortcut(apps.getShortcutIconDrawable(s, 0), s.getShortLabel(), () -> {
                    try {
                        apps.startShortcut(s, null, null);
                    } catch (RuntimeException e) {
                        Toast.makeText(this, R.string.cannot_open, Toast.LENGTH_SHORT).show();
                    }
                });
            }
        } catch (RuntimeException e) { // 잠긴 프로필 등
            Log.w(TAG, "No shortcuts for " + app.id, e);
        }
    }

    private final class HomeHost implements HomeView.Host {
        @Override public void open(AppEntry app, View icon) { launch(app, icon); }
        @Override public void menu(AppEntry app, AppCell cell) { appMenu(app, cell); }
        @Override public void openApps() { settle(true, Ui.SLOW); }
        @Override public void micTapped() { listen(); }
        @Override public void homeChanged() { store.save(home.items(), home.pageCount(), home.mainPage()); }
        @Override public void editPageChanged() { updateEdit(); }
        @Override public void pageHeld(View card, int page) {
            Bitmap shot = Bitmap.createBitmap(Math.max(1, card.getWidth() / 2), Math.max(1, card.getHeight() / 2), Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(shot);
            canvas.scale(0.5f, 0.5f);
            try {
                card.draw(canvas);
            } catch (RuntimeException e) { // 하드웨어 비트맵을 쓰는 위젯이 있으면 빈 카드로 보여준다
                shot.eraseColor(0x40FFFFFF);
            }
            ghost.setImageBitmap(shot);
            ghostSize(Math.round(card.getWidth() * HomeView.EDIT_SCALE * 0.82f), Math.round(card.getHeight() * HomeView.EDIT_SCALE * 0.82f));
            pressedPage = page;
            root.armItemDrag();
        }
        @Override public void editTapped() {
            if (home.onNewPage()) {
                home.addPage();
                updateEdit();
                return;
            }
            if (AppCell.selected != null) { // 선택 중에는 빈 곳을 탭하면 선택을 끝낸다
                endSelect();
                return;
            }
            edit(false);
        }
        @Override public View widgetView(HomeItem item) { return makeWidget(item); }
        @Override public void widgetMenu(HomeItem item, WidgetFrame frame) { showWidgetMenu(item, frame); }
        @Override public void searchTapped() {
            settle(true, Ui.SLOW);
            drawer.openSearch();
        }

        /** 편집 모드에서 앱을 탭할 때마다 고른 목록에 넣고 뺀다. */
        @Override public void selectToggled(HomeItem item) {
            if (item == null || item.app == null || item.isWidget() || item.isFolder()) return;
            if (AppCell.selected == null) {
                AppCell.selected = new java.util.LinkedHashSet<>();
                edit.topVisible(false); // 위쪽 자리를 고르기 막대에 내어 준다
                selectBar = new LinearLayout(MainActivity.this);
                selectBar.setGravity(Gravity.CENTER_VERTICAL);
                selectBar.setPadding(Ui.dp(MainActivity.this, 6), 0, Ui.dp(MainActivity.this, 6), 0);
                selectBar.setBackground(Ui.round(0xF226282E, Ui.dp(MainActivity.this, 25)));
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, Ui.dp(MainActivity.this, 50), Gravity.TOP | Gravity.CENTER_HORIZONTAL);
                lp.topMargin = ((FrameLayout.LayoutParams) removeZone.getLayoutParams()).topMargin;
                root.addView(selectBar, root.indexOfChild(removeZone), lp);
                root.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            }
            if (!AppCell.selected.remove(item.app.id)) AppCell.selected.add(item.app.id);
            if (AppCell.selected.isEmpty()) {
                endSelect();
                return;
            }
            fillEditBar();
            home.selectionChanged();
        }

        private void fillEditBar() {
            selectBar.removeAllViews();
            barButton(getString(R.string.cancel), MainActivity.this::endSelect);
            TextView count = Ui.text(MainActivity.this, getString(R.string.selected_count, AppCell.selected.size()), 14.5f, 0xFFFFFFFF);
            count.setPadding(Ui.dp(MainActivity.this, 10), 0, Ui.dp(MainActivity.this, 10), 0);
            selectBar.addView(count);
            barButton(getString(R.string.make_folder), () -> groupSelected(new ArrayList<>(AppCell.selected)));
            barButton(getString(R.string.remove_home), () -> removeSelected(new ArrayList<>(AppCell.selected)));
        }
    }

    /** 고른 앱들을 첫 앱이 있던 자리에 폴더 하나로 묶는다. */
    private void groupSelected(List<String> ids) {
        for (String id : ids) {
            HomeItem i = home.find(id);
            if (i == null || i.isWidget() || i.isFolder()) return;
        }
        if (ids.size() < 2) return;
        FolderStore.Folder f = homeFolders.create("");
        for (String id : ids) {
            homeFolders.move(id, f);
            if (!id.equals(ids.get(0))) home.remove(id);
        }
        homeFolders.save();
        home.replace(ids.get(0), new HomeItem(HomeItem.FOLDER + f.id));
        endSelect();
        onAppsChanged();
    }

    /** 고른 앱들을 홈 화면에서 모두 치운다. 앱은 앱스 화면에 남는다. */
    private void removeSelected(List<String> ids) {
        endSelect();
        boolean changed = false;
        for (String id : ids) {
            HomeItem i = home.find(id);
            if (i == null) continue;
            if (i.isWidget()) forgetWidget(i.widgetId());
            home.remove(id);
            changed = true;
        }
        if (changed) onAppsChanged();
    }

    private void listen() {
        request(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH), VOICE);
    }

    // ---- 위젯 ----

    private void ghostSize(int w, int h) {
        ghost.getLayoutParams().width = w;
        ghost.getLayoutParams().height = h;
        ghost.requestLayout();
    }

    private View makeWidget(HomeItem item) {
        int id = item.widgetId();
        View view = widgetViews.get(id);
        if (view == null) {
            AppWidgetProviderInfo info = widgets.getAppWidgetInfo(id);
            if (info != null) {
                try {
                    view = widgetHost.createView(getApplicationContext(), id, info);
                    view.setPadding(0, 0, 0, 0);
                    View drawn = ((AppWidgetHostView) view).getChildCount() > 0 ? ((AppWidgetHostView) view).getChildAt(0) : null;
                    if (drawn != null && drawn.getLayoutParams() instanceof FrameLayout.LayoutParams) {
                        ((FrameLayout.LayoutParams) drawn.getLayoutParams()).gravity = Gravity.CENTER;
                    }
                    widgetViews.put(id, view);
                } catch (RuntimeException e) {
                    Log.w(TAG, "Widget failed " + id, e);
                }
            }
        }
        if (view == null) { // 위젯을 준 앱이 없어졌거나 준비되지 않았다
            TextView t = Ui.text(this, getString(R.string.widget_missing), 13, 0xCCFFFFFF);
            t.setGravity(Gravity.CENTER);
            t.setBackground(Ui.round(0x33000000, Ui.dp(this, 22)));
            return t;
        }
        sizeWidget(item, view);
        return view;
    }

    @SuppressWarnings("deprecation")
    private void sizeWidget(HomeItem item, View view) {
        if (!(view instanceof AppWidgetHostView)) return;
        float d = getResources().getDisplayMetrics().density;
        int w = (int) (home.cellWidth() * item.w / d) - 10, h = (int) (home.cellHeight() * item.h / d) - 10;
        ((AppWidgetHostView) view).updateAppWidgetSize(null, w, h, w, h);
    }

    private void showWidgetMenu(HomeItem item, WidgetFrame frame) {
        dismissMenu();
        root.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        AppWidgetProviderInfo info = widgets.getAppWidgetInfo(item.widgetId());
        boolean locked = prefs.flag(Prefs.LOCKED, false);
        GlassMenu m = new GlassMenu(this).passive().title(widgetName(item), () -> {
            dismissMenu();
            if (info != null) appInfo(info.provider, info.getProfile());
        });
        if (!locked) m.button(R.drawable.ic_delete, R.string.remove_home, () -> {
            dismissMenu();
            home.remove(item.key);
            forgetWidget(item.widgetId());
        });
        if (info != null && info.configure != null && Build.VERSION.SDK_INT >= 28
                && (info.widgetFeatures & AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE) != 0) {
            m.button(R.drawable.ic_settings, R.string.settings, () -> {
                dismissMenu();
                try {
                    widgetHost.startAppWidgetConfigureActivityForResult(this, item.widgetId(), 0, 0, null);
                } catch (RuntimeException e) {
                    Toast.makeText(this, R.string.cannot_open, Toast.LENGTH_SHORT).show();
                }
            });
        }
        resizer = new ResizeOverlay(this, home.boundsOf(item), home.cellWidth(), home.cellHeight(), new ResizeOverlay.Host() {
            @Override public Rect resize(int l, int t, int r, int b) {
                if (!locked) home.stretch(item, item.x + l, item.y + t, item.w - l + r, item.h - t + b);
                return home.boundsOf(item);
            }
            @Override public void done() { dismissMenu(); }
            @Override public void touched() { if (menu != null) menu.dismiss(); }
        });
        root.addView(resizer, root.indexOfChild(removeZone), new FrameLayout.LayoutParams(-1, -1));
        home.resizing(!locked);
        menu = m.show(root, home.boundsOf(item));
        pressedPage = -1;
        pressedItem = item;
        fromFolder = null;
        fromHome = true;
        fromDock = false;
        if (frame.getWidth() > 0 && frame.getHeight() > 0) {
            Bitmap shot = Bitmap.createBitmap(frame.getWidth(), frame.getHeight(), Bitmap.Config.ARGB_8888);
            try {
                frame.draw(new Canvas(shot));
            } catch (RuntimeException e) { // 하드웨어 비트맵을 쓰는 위젯은 그림자를 만들 수 없다
                shot.eraseColor(0x55FFFFFF);
            }
            ghost.setImageBitmap(shot);
            ghostSize(frame.getWidth(), frame.getHeight());
        }
        if (!locked) root.armItemDrag();
    }

    private CharSequence widgetName(HomeItem item) {
        AppWidgetProviderInfo info = widgets.getAppWidgetInfo(item.widgetId());
        return info == null ? getString(R.string.widgets) : info.loadLabel(getPackageManager());
    }

    private void forgetWidget(int id) {
        widgetViews.remove(id);
        widgetHost.deleteAppWidgetId(id);
    }

    private void openWidgetPicker() { request(new Intent(this, WidgetPickerActivity.class), PICK_WIDGET); }

    private void request(Intent intent, int code) {
        try {
            startActivityForResult(intent, code, Ui.opening(this));
        } catch (RuntimeException e) {
            Log.w(TAG, "Cannot start " + intent, e);
            Toast.makeText(this, R.string.cannot_open, Toast.LENGTH_SHORT).show();
        }
    }

    @SuppressWarnings("deprecation")
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == VOICE) {
            List<String> words = data == null ? null : data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (result != RESULT_OK || words == null || words.isEmpty()) return;
            settle(true, Ui.SLOW);
            drawer.searchFor(words.get(0));
            return;
        }
        if (request == PICK_WIDGET && result == RESULT_OK && data != null) {
            ComponentName provider = data.getParcelableExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER);
            UserHandle user = data.getParcelableExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE);
            if (provider == null || user == null) return;
            pendingWidget = widgetHost.allocateAppWidgetId();
            if (widgets.bindAppWidgetIdIfAllowed(pendingWidget, user, provider, null)) setUpWidget();
            else request(new Intent(AppWidgetManager.ACTION_APPWIDGET_BIND) // 처음 한 번 시스템이 허용 여부를 묻는다
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pendingWidget)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, user), BIND_WIDGET);
        } else if ((request == BIND_WIDGET || request == SETUP_WIDGET) && pendingWidget != -1) {
            if (result != RESULT_OK) {
                widgetHost.deleteAppWidgetId(pendingWidget);
                pendingWidget = -1;
            } else if (request == BIND_WIDGET) setUpWidget();
            else placeWidget();
        }
    }

    private void setUpWidget() {
        AppWidgetProviderInfo info = widgets.getAppWidgetInfo(pendingWidget);
        boolean optional = info != null && Build.VERSION.SDK_INT >= 28
                && (info.widgetFeatures & AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL) != 0;
        if (info == null || info.configure == null || optional) {
            placeWidget();
            return;
        }
        try {
            widgetHost.startAppWidgetConfigureActivityForResult(this, pendingWidget, 0, SETUP_WIDGET, null);
        } catch (ActivityNotFoundException | SecurityException e) {
            placeWidget();
        }
    }

    private void placeWidget() {
        int id = pendingWidget;
        pendingWidget = -1;
        AppWidgetProviderInfo info = widgets.getAppWidgetInfo(id);
        if (info == null) {
            widgetHost.deleteAppWidgetId(id);
            Toast.makeText(this, R.string.cannot_open, Toast.LENGTH_SHORT).show();
            return;
        }
        home.post(() -> {
            HomeItem item = HomeItem.widget(id);
            item.w = Math.max(1, (int) Math.ceil(info.minWidth / (double) home.cellWidth()));
            item.h = Math.max(1, (int) Math.ceil(info.minHeight / (double) home.cellHeight()));
            home.add(item);
        });
    }

    private final class DrawerHost implements DrawerView.Host {
        @Override public void open(AppEntry app, View icon) {
            drawer.remember();
            launch(app, icon);
        }
        @Override public void menu(AppEntry app, AppCell cell) { appMenu(app, cell); }
        @Override public void voiceSearch() { listen(); }
        @Override public void openSystem(Intent intent) { start(intent); }
        @Override public void searchAgain(String text) { drawer.searchFor(text); }
        @Override public void forgetSearches() {
            prefs.ids("recent_searches", new ArrayList<>());
            drawer.refreshFinder();
        }
        @Override public void webSearch(String text) { start(new Intent(Intent.ACTION_WEB_SEARCH).putExtra("query", text)); }

        /** 최근에 연 앱을 앞에 두고, 모자라면 독과 나머지 앱으로 채운다. */
        @Override public List<AppEntry> suggestions(int count) {
            Map<String, AppEntry> byId = new HashMap<>();
            List<AppEntry> all = visible(Prefs.SORT_NAME);
            for (AppEntry app : all) byId.put(app.id, app);
            Set<AppEntry> out = new java.util.LinkedHashSet<>(resolve("recent_items", byId));
            out.addAll(resolve(DOCK, byId));
            for (AppEntry app : all) if (out.size() < count) out.add(app);
            return new ArrayList<>(out);
        }
        @Override public void drawerMenu(View anchor) {
            dismissMenu();
            drawer.hideKeyboard();
            menu = new GlassMenu(MainActivity.this)
                    .item(R.string.section_sort, false, () -> sortMenu(anchor))
                    .item(R.string.tidy, false, MainActivity.this::tidyDrawer)
                    .item(R.string.settings, false, () -> openSettings(SettingsActivity.APPS))
                    .show(root, boundsOf(anchor));
        }

        private void sortMenu(View anchor) {
            int now = prefs.sort();
            boolean back = prefs.reverse();
            GlassMenu m = new GlassMenu(MainActivity.this);
            if (!prefs.text(SLOTS, "").isEmpty()) m.item(R.string.sort_custom, now == Prefs.SORT_CUSTOM, () -> sort(Prefs.SORT_CUSTOM, false));
            menu = m.item(R.string.sort_name_up, now == Prefs.SORT_NAME && !back, () -> sort(Prefs.SORT_NAME, false))
                    .item(R.string.sort_name_down, now == Prefs.SORT_NAME && back, () -> sort(Prefs.SORT_NAME, true))
                    .item(R.string.sort_new, now == Prefs.SORT_INSTALL && !back, () -> sort(Prefs.SORT_INSTALL, false))
                    .item(R.string.sort_old, now == Prefs.SORT_INSTALL && back, () -> sort(Prefs.SORT_INSTALL, true))
                    .show(root, boundsOf(anchor));
        }

        private void sort(int mode, boolean reverse) {
            prefs.sort(mode);
            prefs.reverse(reverse);
            onAppsChanged();
            drawer.toStart();
        }
    }

    // ---- 앱 끌어서 놓기 ----

    @Override public void itemDragStart(float x, float y) {
        dismissMenu();
        if (pressedPage >= 0) {
            itemDragging = true;
            ghost.animate().cancel();
            ghost.setAlpha(0.95f);
            ghost.setScaleX(1.2f);
            ghost.setScaleY(1.2f);
            ghost.setVisibility(View.VISIBLE);
            ghost.animate().scaleX(1f).scaleY(1f).setDuration(Ui.BASE).setInterpolator(Ui.EASE).start();
            edit.state(false, false, true);
            home.liftPage(pressedPage);
            return;
        }
        itemDragging = true;
        if (openId != null && folderView != null) { // 폴더 안에서는 순서를 바꾸고, 밖으로 나가면 꺼낸다
            folderDrag = true;
            liftGhost();
            if (pressedCell != null) pressedCell.ghost(true);
            return;
        }
        beginDrag();
    }

    private boolean folderDrag;

    private void liftGhost() {
        root.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        ghost.animate().cancel();
        ghost.setAlpha(0.95f);
        ghost.setScaleX(1f);
        ghost.setScaleY(1f);
        ghost.setVisibility(View.VISIBLE);
        ghost.animate().scaleX(1.1f).scaleY(1.1f).setDuration(Ui.BASE).setInterpolator(Ui.SPRING).start(); // 손끝으로 떠오른다
        if (dragGroup != null && dragGroup.size() > 1) { // 몇 개를 함께 끄는지 보여준다
            ghostCount.setText(String.valueOf(dragGroup.size()));
            ghostCount.setVisibility(View.VISIBLE);
        }
    }

    private void setHover(AppCell cell, int mode) {
        if (cell != hoverCell) {
            if (hoverCell != null) hoverCell.hover(AppCell.NONE);
            hoverCell = cell;
            if (cell != null) root.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        }
        hoverMode = cell == null ? AppCell.NONE : mode;
        if (cell != null) cell.hover(mode);
    }

    private int hoverMode;

    private void beginDrag() {
        closeFolder();
        if (animator != null) animator.cancel();
        overRemove = false;
        overDelete = false;
        canDrop = false;
        liftGhost();
        if (dragGroup == null) endSelect(); // 함께 끄는 중에는 고른 상태를 유지한다
        if (progress > 0.5f) { // 앱스 화면 안에서 끄는 동안: 다른 앱 위에 놓으면 폴더, 맨 위로 가져가면 홈 화면
            drawerDrag = true;
            boolean canLeave = !prefs.flag(Prefs.LOCKED, false) && !prefs.flag(Prefs.HOME_ONLY, false);
            removeZone.setText(R.string.move_home);
            removeZone.setVisibility(canLeave ? View.VISIBLE : View.GONE);
            removeZone.setBackground(Ui.round(0xCC303238, Ui.dp(this, 24)));
            placeZones(dragGroup != null); // 여러 개면 왼쪽·오른쪽으로 나눈다
            if (dragGroup != null && canLeave) { // 오른쪽 위: 고른 앱들 삭제
                deleteZone.setVisibility(View.VISIBLE);
                deleteZone.setBackground(Ui.round(0xCC303238, Ui.dp(this, 24)));
            }
            if (selectBar != null) selectBar.setVisibility(View.INVISIBLE); // 자리만 비워 둔다
            if (pressedCell != null) pressedCell.ghost(true);
            if (dragGroup != null) drawer.ghostApps(dragGroup, true);
            return;
        }
        removeZone.setText(R.string.remove_home);
        removeZone.setVisibility(fromHome || fromDock || fromFolder != null ? View.VISIBLE : View.GONE);
        removeZone.setBackground(Ui.round(0x99303238, Ui.dp(this, 24)));
        if (dragGroup != null) home.dragGroup(dragGroup);
        home.dragBegin(pressedItem);
        if (dragGroup != null) home.ghostGroup(dragGroup, true);
    }

    @Override public void itemDrag(float x, float y) {
        if (!itemDragging) return;
        if (pressedPage >= 0) {
            ghost.setTranslationX(x - ghost.getLayoutParams().width / 2f);
            ghost.setTranslationY(y - ghost.getLayoutParams().height / 2f);
            home.hoverPage(x);
            return;
        }
        ghost.setTranslationX(x - ghost.getLayoutParams().width / 2f);
        ghost.setTranslationY(y - ghost.getLayoutParams().height * (pressedItem.isWidget() ? 0.5f : 0.75f));
        followGhost();
        if (folderDrag) {
            if (folderView != null && folderView.holds(x, y)) {
                AppCell over = folderView.cellAt(x, y - ghost.getLayoutParams().height * 0.25f);
                if (over != null && over.app != null && over.app.id.equals(pressedItem.key)) over = null;
                setHover(over, AppCell.PLACE);
                return;
            }
            folderDrag = false;
            setHover(null, AppCell.NONE);
            beginDrag();
        }
        if (drawerDrag) {
            if (dragGroup != null) { // 여러 개: 왼쪽 위는 홈 화면으로, 오른쪽 위는 삭제
                boolean left = overZone(removeZone, x, y), right = overZone(deleteZone, x, y);
                if (left != overRemove) {
                    overRemove = left;
                    removeZone.setBackground(Ui.round(left ? 0xFFE5484D : 0xCC303238, Ui.dp(this, 24)));
                    root.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                }
                if (right != overDelete) {
                    overDelete = right;
                    deleteZone.setBackground(Ui.round(right ? 0xFFE5484D : 0xCC303238, Ui.dp(this, 24)));
                    root.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                }
                if (left || right) {
                    setHover(null, AppCell.NONE);
                    drawer.dragNear(x, y);
                    return;
                }
            } else if (removeZone.getVisibility() == View.VISIBLE && y < removeZone.getBottom() + Ui.dp(this, 10)) {
                leaveDrawer();
                return;
            }
            float gy = y - ghost.getLayoutParams().height * 0.25f;
            AppCell over = drawer.cellAt(x, gy);
            if (over != null && over.app != null && slotKey(over.app).equals(pressedItem.key)) over = null;
            if (over != null && dragGroup != null && over.app != null && dragGroup.contains(over.app.id)) over = null; // 함께 끄는 앱 위에서는 반응하지 않는다
            if (over == null) setHover(null, AppCell.NONE);
            else if (!pressedItem.isFolder() && over.app != null && nearIcon(over, x, gy)) setHover(over, AppCell.MERGE);
            else if (drawer.slotOf(over) >= 0) setHover(over, AppCell.PLACE);
            else setHover(null, AppCell.NONE);
            drawer.dragNear(x, y);
            return;
        }
        boolean remove = (fromHome || fromDock || fromFolder != null) && y < removeZone.getBottom() + Ui.dp(this, 16);
        if (remove != overRemove) {
            overRemove = remove;
            removeZone.setBackground(Ui.round(remove ? 0xFFE5484D : 0x99303238, Ui.dp(this, 24)));
            root.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        }
        if (remove) {
            home.dragOut(fromDock, fromHome);
            canDrop = true;
        } else {
            canDrop = home.dragOver(x, y, fromDock, fromHome);
            ghost.setAlpha(canDrop ? 0.95f : 0.5f);
        }
    }

    /** 아이콘 한가운데면 합치기, 가장자리면 그 자리에 끼우기. */
    private boolean nearIcon(AppCell cell, float x, float y) {
        Rect r = boundsOf(cell.icon);
        return Math.abs(x - r.centerX()) < r.width() * 0.32f && Math.abs(y - r.centerY()) < r.height() * 0.32f;
    }

    private void dropInFolder(boolean cancelled) {
        folderDrag = false;
        AppCell onto = cancelled ? null : hoverCell;
        AppEntry target = onto == null ? null : onto.app;
        setHover(null, AppCell.NONE);
        if (pressedCell != null) pressedCell.ghost(false);
        FolderStore.Folder f = openId == null ? null : folderOf(openId);
        if (f != null && target != null && folderView != null) {
            int to = f.apps.indexOf(target.id);
            f.apps.remove(pressedItem.key);
            f.apps.add(Math.max(0, Math.min(to, f.apps.size())), pressedItem.key);
            folders.save();
            homeFolders.save();
            Map<String, AppEntry> byId = new HashMap<>();
            for (AppEntry app : visible(Prefs.SORT_NAME)) byId.put(app.id, app);
            folderView.refresh(members(f, byId));
        }
        ghost.animate().alpha(0f).scaleX(0.8f).scaleY(0.8f).setDuration(Ui.FAST).setInterpolator(Ui.EASE)
                .withEndAction(() -> ghost.setVisibility(View.GONE)).start();
        if (staleApps) {
            staleApps = false;
            onAppsChanged();
        }
    }

    /** 앱스 화면에서 맨 위로 끌고 가면 홈 화면이 나타나고 끌기가 이어진다. */
    private void leaveDrawer() {
        endDrawerDrag();
        fromFolder = null; // 앱스 화면의 폴더에서는 빠지지 않는다
        if (pressedItem.isFolder()) { // 앱스 화면의 폴더는 그대로 두고 홈 화면용으로 하나 더 만든다
            FolderStore.Folder from = folders.byId(pressedItem.folderId()), copy = homeFolders.create(from == null ? "" : from.name);
            if (from != null) {
                copy.color = from.color;
                copy.apps.addAll(from.apps);
            }
            homeFolders.save();
            pressedItem = HomeItem.of(new AppEntry(copy, pressedItem.app.members));
        }
        root.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        settle(false, Ui.SLOW);
        home.dragBegin(pressedItem);
    }

    private void endDrawerDrag() {
        drawerDrag = false;
        drawer.dragDone();
        setHover(null, AppCell.NONE);
        if (pressedCell != null) pressedCell.ghost(false);
        removeZone.setVisibility(View.GONE);
    }

    private void dropInDrawer(boolean cancelled) {
        AppCell onto = cancelled ? null : hoverCell;
        int mode = hoverMode, slot = onto == null ? -1 : drawer.slotOf(onto);
        Rect spot = onto == null ? null : boundsOf(onto.icon);
        endDrawerDrag();
        boolean fromBox = !cancelled && fromFolder != null && folders.byId(fromFolder) != null;
        if (onto != null && mode == AppCell.MERGE && onto.app != null && pressedItem.app != null) mergeInDrawer(onto, pressedItem.app); // 위젯(app=null)은 병합 제외 — NPE 방지
        else if (!cancelled && (slot >= 0 || fromBox)) {
            if (slot >= 0) placeInDrawer(pressedItem.key, slot);
            if (fromBox) folders.move(pressedItem.key, null); // 폴더에서 꺼내 놓았다
            onAppsChanged();
        }
        if (spot != null) ghost.animate().translationX(spot.centerX() - ghost.getLayoutParams().width / 2f)
                .translationY(spot.centerY() - ghost.getLayoutParams().height / 2f);
        ghost.animate().alpha(0f).scaleX(0.4f).scaleY(0.4f).setDuration(Ui.FAST).setInterpolator(Ui.EASE)
                .withEndAction(() -> ghost.setVisibility(View.GONE)).start();
        if (staleApps) {
            staleApps = false;
            onAppsChanged();
        }
    }

    @Override public void itemDrop(boolean cancelled) {
        if (!itemDragging) return;
        if (!cancelled) itemDrag(root.lastX(), root.lastY()); // 페이지가 막 넘어갔어도 지금 위치로 다시 계산한다
        itemDragging = false;
        if (pressedPage >= 0) {
            pressedPage = -1;
            home.dropPage(cancelled);
            updateEdit();
            ghost.animate().translationX((root.getWidth() - ghost.getLayoutParams().width) / 2f)
                    .translationY((root.getHeight() - ghost.getLayoutParams().height) / 2f).scaleX(1.2f).scaleY(1.2f).alpha(0f)
                    .setDuration(Ui.BASE).setInterpolator(Ui.EASE).withEndAction(() -> ghost.setVisibility(View.GONE)).start();
            if (staleApps) {
                staleApps = false;
                onAppsChanged();
            }
            return;
        }
        if (folderDrag) {
            dropInFolder(cancelled);
            return;
        }
        if (dragGroup != null) {
            dropGroup(cancelled);
            return;
        }
        if (drawerDrag) {
            dropInDrawer(cancelled);
            return;
        }
        boolean keep = canDrop && !cancelled;
        String onto = keep ? home.combineKey() : null;
        boolean toDock = ghost.getTranslationY() + ghost.getLayoutParams().height / 2f > home.getHeight() * 0.8f;
        HomeItem landed = keep && !overRemove && !toDock ? home.landing() : null;
        home.dragEnd(keep);
        store(DOCK, home.dock());
        if (onto != null) mergeOnHome(onto, pressedItem.app);
        else if (keep && fromFolder != null && pressedItem.app != null && homeFolders.byId(fromFolder) != null) {
            homeFolders.move(pressedItem.app.id, null);
            pruneHomeFolders();
            onAppsChanged();
        } else if (keep && overRemove && pressedItem.isFolder()) {
            homeFolders.folders.removeIf(f -> f.id.equals(pressedItem.folderId()));
            homeFolders.save();
        }
        if (keep && overRemove && pressedItem.isWidget()) forgetWidget(pressedItem.widgetId());
        if (!keep && !cancelled) {
            Toast.makeText(this, toDock && !pressedItem.isWidget() && !pressedItem.isFolder() ? getString(R.string.dock_full, HomeView.dockMax(this))
                    : getString(R.string.no_space), Toast.LENGTH_SHORT).show();
        }
        if (pressedItem.isFolder() && !home.has(pressedItem.key)) { // 놓지 못한 홈 화면용 폴더는 남기지 않는다
            homeFolders.folders.removeIf(f -> f.id.equals(pressedItem.folderId()));
            homeFolders.save();
        }
        if (pressedItem.isFolder()) staleApps = true;
        fromFolder = null;
        removeZone.setVisibility(View.GONE);
        if (landed != null) { // 놓은 자리로 빨려 들어간다
            Rect spot = home.boundsOf(landed);
            float y = pressedItem.isWidget() || !Ui.homeLabels ? spot.centerY() : spot.centerY() - Ui.dp(this, 13);
            ghost.animate().translationX(spot.centerX() - ghost.getLayoutParams().width / 2f)
                    .translationY(y - ghost.getLayoutParams().height / 2f).scaleX(0.9f).scaleY(0.9f).alpha(0f)
                    .setDuration(Ui.FAST).setInterpolator(Ui.EASE).withEndAction(() -> ghost.setVisibility(View.GONE)).start();
        } else {
            ghost.animate().alpha(0f).scaleX(0.5f).scaleY(0.5f).setDuration(Ui.FAST).setInterpolator(Ui.EASE)
                    .withEndAction(() -> ghost.setVisibility(View.GONE)).start();
        }
        if (staleApps) {
            staleApps = false;
            onAppsChanged();
        }
    }

    /** 여러 앱을 함께 놓기: 다른 앱 위면 새 폴더로, 폴더 위면 그 안으로, 서랍 위쪽은 왼쪽 홈 이동·오른쪽 삭제. */
    private void dropGroup(boolean cancelled) {
        boolean inDrawer = drawerDrag;
        List<String> ids = new ArrayList<>(dragGroup);
        boolean left = inDrawer && overRemove && !cancelled;
        boolean del = inDrawer && overDelete && !cancelled;
        AppCell onto = inDrawer && !cancelled ? hoverCell : null;
        int mode = hoverMode, at = onto == null ? -1 : drawer.slotOf(onto);
        Rect spot = onto == null ? null : boundsOf(onto.icon);
        if (inDrawer) endDrawerDrag();
        if (cancelled) {
            finishGroupDrag(null);
            onAppsChanged(); // 숨겼던 칸을 되살린다
            return;
        }
        if (left) { // 왼쪽 위: 홈 화면으로 이동
            finishGroupDrag(null);
            for (AppEntry app : visible(Prefs.SORT_NAME)) if (ids.contains(app.id) && !home.has(app.id)) home.add(HomeItem.of(app));
            onAppsChanged();
            settle(false, Ui.SLOW);
            return;
        }
        if (del) { // 오른쪽 위: 고른 앱들 삭제
            finishGroupDrag(null);
            Map<String, AppEntry> byId = new HashMap<>();
            for (AppEntry app : visible(Prefs.SORT_NAME)) byId.put(app.id, app);
            for (String id : ids) {
                AppEntry app = byId.get(id);
                if (app == null || app.system) continue;
                start(new Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.packageName, null)).putExtra(Intent.EXTRA_USER, app.user));
            }
            onAppsChanged();
            return;
        }
        if (inDrawer) {
            setHover(null, AppCell.NONE);
            if (onto != null && mode == AppCell.MERGE && onto.app != null) mergeGroupInDrawer(onto, ids);
            else if (at >= 0) { // 그 자리부터 차례로 끼워 넣는다
                List<String> keys = new ArrayList<>(drawerKeys);
                keys.removeAll(ids);
                for (int i = 0; i < ids.size(); i++) keys.add(Math.min(at + i, keys.size()), ids.get(i));
                saveSlots(keys);
                onAppsChanged();
            } else onAppsChanged(); // 그냥 놓으면 원래 자리로
            if (spot != null) ghost.animate().translationX(spot.centerX() - ghost.getLayoutParams().width / 2f)
                    .translationY(spot.centerY() - ghost.getLayoutParams().height / 2f);
            finishGroupDrag(null);
            return;
        }
        // 홈 화면 위
        boolean keep = canDrop;
        String ontoHome = keep && !overRemove ? home.combineKey() : null;
        HomeItem landed = keep && !overRemove ? home.landing() : null;
        home.dragEnd(keep);
        if (ontoHome != null) mergeGroupOnHome(ontoHome, ids);
        else if (keep && overRemove) { // 가운데 위: 홈 화면에서 지우기
            for (String id : ids) home.remove(id);
            onAppsChanged();
        } else if (keep) {
            Map<String, AppEntry> byId = new HashMap<>();
            for (AppEntry app : visible(Prefs.SORT_NAME)) byId.put(app.id, app);
            home.placeGroup(landed, ids, byId);
            store(DOCK, home.dock());
        } else Toast.makeText(this, R.string.no_space, Toast.LENGTH_SHORT).show();
        finishGroupDrag(landed);
    }

    private void finishGroupDrag(HomeItem landed) {
        ghostCount.setVisibility(View.GONE);
        dragGroup = null;
        overRemove = false;
        overDelete = false;
        deleteZone.setVisibility(View.GONE);
        removeZone.setVisibility(View.GONE);
        placeZones(false);
        if (selectBar != null) selectBar.setVisibility(View.VISIBLE);
        endSelect();
        if (landed != null) { // 놓은 자리로 빨려 들어간다
            Rect spot = home.boundsOf(landed);
            float y = !Ui.homeLabels ? spot.centerY() : spot.centerY() - Ui.dp(this, 13);
            ghost.animate().translationX(spot.centerX() - ghost.getLayoutParams().width / 2f)
                    .translationY(y - ghost.getLayoutParams().height / 2f).scaleX(0.9f).scaleY(0.9f).alpha(0f)
                    .setDuration(Ui.FAST).setInterpolator(Ui.EASE).withEndAction(() -> ghost.setVisibility(View.GONE)).start();
        } else {
            ghost.animate().alpha(0f).scaleX(0.5f).scaleY(0.5f).setDuration(Ui.FAST).setInterpolator(Ui.EASE)
                    .withEndAction(() -> ghost.setVisibility(View.GONE)).start();
        }
        if (staleApps) {
            staleApps = false;
            onAppsChanged();
        }
    }

    /** 고른 앱들을 다른 앱과 합쳐 새 폴더로. 폴더 위에 놓으면 그 폴더로 들어간다. */
    private void mergeGroupInDrawer(AppCell onto, List<String> ids) {
        AppEntry target = onto.app;
        if (target.isFolder()) {
            folderTakes(slotKey(target), ids);
            for (String id : ids) folders.move(id, folders.byId(target.folderId));
            onAppsChanged();
            return;
        }
        FolderStore.Folder f = folders.create("");
        List<String> all = new ArrayList<>();
        all.add(target.id);
        all.addAll(ids);
        folderTakes(HomeItem.FOLDER + f.id, all);
        folders.move(target.id, f);
        for (String id : ids) folders.move(id, f);
        Rect spot = boundsOf(onto.icon);
        onAppsChanged();
        root.postDelayed(() -> openFolder(f.id, false, spot), 260);
    }

    /** 홈 화면에서 고른 앱들을 다른 앱과 합쳐 새 폴더로. */
    private void mergeGroupOnHome(String onto, List<String> ids) {
        HomeItem target = home.find(onto);
        if (target == null || target.app == null) return;
        if (target.app.isFolder()) {
            for (String id : ids) homeFolders.move(id, homeFolders.byId(target.app.folderId));
        } else {
            FolderStore.Folder f = homeFolders.create("");
            f.apps.add(target.app.id);
            homeFolders.move(target.app.id, f);
            for (String id : ids) homeFolders.move(id, f);
            Rect spot = home.boundsOf(target);
            home.replace(onto, new HomeItem(HomeItem.FOLDER + f.id));
            root.postDelayed(() -> openFolder(f.id, false, spot), 260);
        }
        pruneHomeFolders();
        onAppsChanged();
    }

    /** 위쪽 존 위에 있는지. */
    private boolean overZone(View zone, float x, float y) {
        return zone.getVisibility() == View.VISIBLE && x >= zone.getLeft() - Ui.dp(this, 10)
                && x <= zone.getRight() + Ui.dp(this, 10) && y >= 0 && y <= zone.getBottom() + Ui.dp(this, 10);
    }

    /** 위쪽 존을 가운데 하나로 둘지, 왼쪽·오른쪽 둘로 나눌지. */
    private void placeZones(boolean split) {
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) removeZone.getLayoutParams();
        if (split) {
            lp.gravity = Gravity.TOP | Gravity.START;
            lp.leftMargin = Ui.dp(this, 14);
            lp.rightMargin = 0;
        } else {
            lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
            lp.leftMargin = lp.rightMargin = 0;
        }
        removeZone.requestLayout();
    }

    /** 함께 끄는 개수 배지가 고스트를 따라간다. */
    private void followGhost() {
        ghostCount.setTranslationX(ghost.getTranslationX() + ghost.getLayoutParams().width - Ui.dp(this, 14));
        ghostCount.setTranslationY(ghost.getTranslationY() - Ui.dp(this, 8));
    }

    /** 일시적으로 안 보이는 앱(업데이트 중 등)의 자리는 지우지 않고 뒤에 남겨 둔다. */
    private void store(String key, List<AppEntry> apps) {
        Set<String> installed = new HashSet<>();
        for (AppEntry app : visible(Prefs.SORT_NAME)) installed.add(app.id);
        List<String> ids = new ArrayList<>();
        for (AppEntry app : apps) ids.add(app.id);
        for (String id : prefs.ids(key)) if (!installed.contains(id) && !ids.contains(id)) ids.add(id);
        prefs.ids(key, ids);
    }

    private void openSettings(int page) { start(new Intent(this, SettingsActivity.class).putExtra(SettingsActivity.PAGE, page)); }

    // ---- 앱스 화면 열고 닫기 ----

    @Override public boolean canDrag(boolean up) {
        if (folderView != null || home.editing() || resizer != null) return false;
        if (progress <= 0) return up && !prefs.flag(Prefs.HOME_ONLY, false) && !home.widgetScrolls(root.downX(), root.downY(), true);
        if (progress >= 1) return !up && drawer.atTop();
        return true;
    }

    @Override public boolean pulledDown() {
        if (progress > 0 || folderView != null || home.editing() || resizer != null || !prefs.flag(Prefs.PULL_DOWN, true)
                || home.widgetScrolls(root.downX(), root.downY(), false)) return false;
        dismissMenu();
        try { // 공개된 방법이 없어 다른 런처들과 같은 방식을 쓴다
            @SuppressLint("WrongConstant") Object bar = getSystemService("statusbar");
            Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(bar);
        } catch (ReflectiveOperationException | RuntimeException e) {
            Log.w(TAG, "Cannot open notifications", e);
            return false;
        }
        return true;
    }

    @Override public void dragStart() {
        if (animator != null) animator.cancel();
        dismissMenu();
        drawer.hideKeyboard();
        dragFrom = progress;
    }

    @Override public void drag(float dy) {
        applyProgress(Ui.clamp(dragFrom - dy / Math.max(1f, root.getHeight() * 0.5f)));
    }

    @Override public void dragEnd(float vy) {
        boolean open = Math.abs(vy) > Ui.dp(this, 400) ? vy < 0 : progress > (dragFrom > 0.5f ? 0.75f : 0.25f);
        settle(open, 320);
    }

    @Override public void longPress(float x, float y) {
        if (progress > 0 || folderView != null || home.editing() || resizer != null || hitsControl(root, (int) x, (int) y)) return;
        root.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        if (prefs.flag(Prefs.LOCKED, false)) {
            menu = new GlassMenu(this)
                    .add(R.drawable.ic_lock, R.string.unlock, () -> prefs.flag(Prefs.LOCKED, false, false))
                    .add(R.drawable.ic_settings, R.string.settings_title, () -> openSettings(SettingsActivity.HOME))
                    .show(root, new Rect((int) x, (int) y, (int) x, (int) y));
            return;
        }
        edit(true);
    }

    // ---- 홈 화면 편집 모드 ----

    private void edit(boolean on) {
        if (home.editing() == on) return;
        dismissMenu();
        if (AppCell.selected != null) endSelect(); // 이전에 고른 것이 남아 있으면 치운다
        home.edit(on);
        edit.show(on);
        root.setBackgroundColor(on ? 0x66000000 : Color.TRANSPARENT);
        updateEdit();
    }

    private void updateEdit() {
        edit.state(home.currentPage() == home.mainPage(), home.canRemovePage(), home.onNewPage());
    }

    private final class EditHost implements EditOverlay.Host {
        @Override public void makeMain() {
            home.makeMain();
            updateEdit();
        }
        @Override public void newPage() {
            home.addPage();
            updateEdit();
        }
        @Override public void deletePage() {
            if (!home.canRemovePage()) return;
            if (home.currentEmpty()) {
                removePage();
                return;
            }
            boolean light = getResources().getBoolean(R.bool.light_bars);
            Ui.show(new AlertDialog.Builder(MainActivity.this, light ? android.R.style.Theme_DeviceDefault_Light_Dialog_Alert
                    : android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle(R.string.remove_page_confirm).setMessage(R.string.remove_page_message)
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.uninstall, (d, w) -> removePage()));
        }
        private void removePage() {
            for (HomeItem i : home.removePage()) if (i.isWidget()) forgetWidget(i.widgetId());
            root.post(MainActivity.this::updateEdit);
        }
        @Override public void wallpaper() { leaveEdit(SettingsActivity.WALLPAPER); }
        @Override public void widgets() {
            edit(false);
            openWidgetPicker();
        }
        @Override public void settings() { leaveEdit(SettingsActivity.HOME); }

        /** 자동 정렬: 어느 쪽부터 채울지 고른다. 고른 방향은 다음에도 기억된다. */
        @Override public void tidy() {
            dismissMenu();
            boolean bottom = prefs.tidyBottom();
            View anchor = edit.tidyButton();
            Rect at = anchor != null && anchor.getWidth() > 0 ? boundsOf(anchor)
                    : new Rect(root.getWidth() / 2, root.getHeight() - Ui.dp(MainActivity.this, 120),
                            root.getWidth() / 2, root.getHeight() - Ui.dp(MainActivity.this, 60));
            menu = new GlassMenu(MainActivity.this)
                    .item(R.string.tidy_top, !bottom, () -> {
                        prefs.tidyBottom(false);
                        home.tidy(false);
                    })
                    .item(R.string.tidy_bottom, bottom, () -> {
                        prefs.tidyBottom(true);
                        home.tidy(true);
                    })
                    .show(root, at);
        }

        /** 설정이 화면을 덮은 뒤 편집을 끝내서, 돌아오면 바로 홈 화면이 보이게 한다. */
        private void leaveEdit(int page) {
            openSettings(page);
            root.postDelayed(() -> edit(false), Ui.BASE);
        }
    }

    /** 앱이나 버튼 위가 아닌 빈 곳을 길게 눌렀는지 확인한다. */
    private static boolean hitsControl(ViewGroup parent, int x, int y) {
        for (int i = 0; i < parent.getChildCount(); i++) {
            View v = parent.getChildAt(i);
            if (v.getVisibility() != View.VISIBLE) continue;
            int cx = x + parent.getScrollX() - v.getLeft(), cy = y + parent.getScrollY() - v.getTop();
            if (cx < 0 || cy < 0 || cx >= v.getWidth() || cy >= v.getHeight()) continue;
            if (v.isClickable() || v instanceof WidgetFrame || v instanceof ViewGroup && hitsControl((ViewGroup) v, cx, cy)) return true;
        }
        return false;
    }

    private void settle(boolean open, int duration) {
        if (animator != null) animator.cancel();
        if (!open) {
            drawer.hideKeyboard();
            endSelect();
        }
        float target = open ? 1 : 0;
        if (duration == 0 || progress == target) {
            applyProgress(target);
            if (!open) drawer.reset();
            return;
        }
        animator = ValueAnimator.ofFloat(progress, target);
        // 남은 거리가 짧을수록 조금 빨리 끝나 손을 뗀 뒤 흐름이 자연스럽다
        animator.setDuration(Math.max(Ui.FAST, Math.round(Ui.SLOW * Math.sqrt(Math.abs(target - progress)))));
        animator.setInterpolator(Ui.EASE);
        animator.addUpdateListener(a -> applyProgress((float) a.getAnimatedValue()));
        animator.addListener(new AnimatorListenerAdapter() {
            private boolean cancelled;
            @Override public void onAnimationCancel(Animator a) { cancelled = true; }
            @Override public void onAnimationEnd(Animator a) {
                if (!cancelled && !open) drawer.reset();
            }
        });
        animator.start();
    }

    private void applyProgress(float p) {
        progress = p;
        home.animate().cancel();
        drawer.animate().cancel();
        float zoom = 0.92f + 0.08f * p;
        drawer.setScaleX(zoom);
        drawer.setScaleY(zoom);
        float out = Ui.clamp(p * 1.8f), in = Ui.clamp((p - 0.15f) / 0.6f);
        home.setAlpha(1 - out);
        home.setScaleX(1 - 0.06f * p);
        home.setScaleY(1 - 0.06f * p);
        home.setVisibility(out >= 1 ? View.INVISIBLE : View.VISIBLE);
        scrim.setAlpha(p);
        scrim.setVisibility(p > 0 ? View.VISIBLE : View.INVISIBLE);
        drawer.setAlpha(in);
        drawer.setTranslationY((1 - p) * root.getHeight() * 0.22f);
        drawer.setVisibility(p > 0 ? View.VISIBLE : View.INVISIBLE);
        // 움직이는 동안에는 화면을 한 장으로 만들어 옮겨 끊김을 줄인다
        int layer = p > 0 && p < 1 ? View.LAYER_TYPE_HARDWARE : View.LAYER_TYPE_NONE;
        if (drawer.getLayerType() != layer) {
            drawer.setLayerType(layer, null);
            home.setLayerType(layer, null);
        }
        lightBars(this, darkText && p < 0.5f);
    }

    private void applyTone(WallpaperColors colors) {
        if (colors == null || Build.VERSION.SDK_INT < 27) return;
        int first = colors.getPrimaryColor().toArgb();
        Color second = colors.getSecondaryColor(), third = colors.getTertiaryColor();
        Ui.wall = new int[]{first, second == null ? first : second.toArgb(), third == null ? first : third.toArgb()};
        darkText = Build.VERSION.SDK_INT >= 31
                ? (colors.getColorHints() & WallpaperColors.HINT_SUPPORTS_DARK_TEXT) != 0
                : Color.luminance(colors.getPrimaryColor().toArgb()) > 0.6f;
        home.tone(darkText);
        lightBars(this, darkText && progress < 0.5f);
    }
}
