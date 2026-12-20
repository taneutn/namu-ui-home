package com.example.galaxyhome;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/** 저장된 설정. 이전 버전의 키를 그대로 써서 기존 설정이 유지된다. */
final class Prefs {
    static final int SORT_NAME = 0;
    static final int SORT_INSTALL = 1;
    static final int SORT_CUSTOM = 2; // 사용자가 직접 놓은 자리와 빈칸을 기억한다
    static final int VERTICAL = 0;
    static final int HORIZONTAL = 1;

    private final SharedPreferences p;

    Prefs(Context c) {
        p = c.getSharedPreferences("galaxy_home_settings", Context.MODE_PRIVATE);
    }

    int sort() {
        int v = p.getInt("sort_mode", SORT_NAME);
        return v == SORT_INSTALL || v == SORT_CUSTOM ? v : SORT_NAME;
    }
    void sort(int v) { p.edit().putInt("sort_mode", v).apply(); }

    int direction() { return p.getInt("drawer_direction", HORIZONTAL) == HORIZONTAL ? HORIZONTAL : VERTICAL; }
    void direction(int v) { p.edit().putInt("drawer_direction", v).apply(); }

    boolean infinite() { return p.getBoolean("infinite_scroll", true); }
    void infinite(boolean v) { p.edit().putBoolean("infinite_scroll", v).apply(); }

    boolean homeClock(boolean fallback) { return p.getBoolean("home_clock", fallback); }
    void setHomeClock(boolean v) { p.edit().putBoolean("home_clock", v).apply(); }

    boolean homeSearch() { return p.getBoolean("home_search", true); }
    void homeSearch(boolean v) { p.edit().putBoolean("home_search", v).apply(); }

    /** 켜면 이름순은 하→가, 설치순은 오래된 것부터. */
    boolean reverse() { return p.getBoolean("sort_reverse", false); }
    void reverse(boolean v) { p.edit().putBoolean("sort_reverse", v).apply(); }

    /** 홈 화면 자동 정렬을 아래에서부터 채울지. 끄면 위에서부터 채운다. */
    boolean tidyBottom() { return p.getBoolean("home_tidy_bottom", true); }
    void tidyBottom(boolean v) { p.edit().putBoolean("home_tidy_bottom", v).apply(); }

    static final String HIDDEN = "hidden_apps", LOCKED = "home_locked", HOME_ONLY = "home_only", NEW_APPS = "add_new_apps",
            APPS_BUTTON = "apps_button", HOME_LABELS = "home_labels", PULL_DOWN = "pull_down",
            ROTATE = "rotate", BADGES = "badges", BADGE_DOT = "badge_dot", ICON_STEP = "icon_step", WIDE = "wide_layout";
    static final String FOLDER_COLUMNS = "folder_columns", FOLDER_ROWS = "folder_rows";

    boolean flag(String key, boolean fallback) { return p.getBoolean(key, fallback); }
    void flag(String key, boolean fallback, boolean v) { p.edit().putBoolean(key, v).apply(); }
    int iconStep() { return Math.max(0, Math.min(2, p.getInt(ICON_STEP, 0))); }
    void iconStep(int v) { p.edit().putInt(ICON_STEP, v).apply(); }

    /** 바뀌면 화면을 새로 만들어야 하는 모양 설정. */
    String look() {
        return iconStep() + "," + text("language", "") + "," + flag(HOME_LABELS, true) + flag(BADGES, true) + flag(BADGE_DOT, false)
                + flag(APPS_BUTTON, false) + flag(WIDE, true) + flag(HOME_ONLY, false);
    }

    static final String HOME_COLUMNS = "home_columns", HOME_ROWS = "home_rows";
    static final String APPS_COLUMNS = "apps_columns", APPS_ROWS = "apps_rows";
    static final int GRID_MIN = 3, GRID_MAX = 10;

    /** 그리드 칸 수. 0이면 화면 크기에 맞춰 자동. */
    int grid(String key) {
        int v = p.getInt(key, 0);
        return v < GRID_MIN || v > GRID_MAX ? 0 : v;
    }
    void grid(String key, int v) { p.edit().putInt(key, v).apply(); }

    boolean searchTop() { return p.getBoolean("search_top", false); }
    void searchTop(boolean v) { p.edit().putBoolean("search_top", v).apply(); }

    boolean showRecent() { return p.getBoolean("show_recent", true); }
    /** 끄면 기록도 함께 지운다. */
    void showRecent(boolean v) {
        SharedPreferences.Editor e = p.edit().putBoolean("show_recent", v);
        if (!v) e.remove("recent_items");
        e.apply();
    }

    void opened(String id) {
        if (!showRecent()) return;
        List<String> ids = ids("recent_items");
        ids.remove(id);
        ids.add(0, id);
        ids("recent_items", new ArrayList<>(ids.subList(0, Math.min(12, ids.size()))));
    }

    /** 이전 버전이 저장한 즐겨찾기(패키지 이름, 순서 없음). */
    Set<String> legacyFavorites() {
        return p.getStringSet("favorites", Collections.<String>emptySet());
    }

    String text(String key, String fallback) { return p.getString(key, fallback); }

    void putAll(String... pairs) {
        SharedPreferences.Editor e = p.edit();
        for (int i = 0; i < pairs.length; i += 2) e.putString(pairs[i], pairs[i + 1]);
        e.apply();
    }

    boolean has(String key) { return p.contains(key); }

    List<String> ids(String key) {
        List<String> out = new ArrayList<>();
        for (String s : p.getString(key, "").split("\n")) if (!s.isEmpty() && !out.contains(s)) out.add(s);
        return out;
    }

    void ids(String key, List<String> ids) {
        p.edit().putString(key, String.join("\n", ids)).apply();
    }
}
