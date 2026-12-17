package com.example.galaxyhome;

import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 홈 화면 배치 저장소. 무엇이 있는지는 공통으로, 어디에 있는지는 세로·가로 화면별로 기억한다. */
final class HomeStore {
    private final String ALL, PAGES, MAIN, OLD_MAIN;
    private final boolean only;

    private final Prefs prefs;
    private final String layoutKey;

    HomeStore(Prefs prefs, boolean landscape) {
        this.prefs = prefs;
        only = prefs.flag(Prefs.HOME_ONLY, false); // '홈 화면만 사용'은 배치를 따로 기억한다
        String end = only ? "_only" : "";
        ALL = "home_all" + end;
        String way = landscape ? "_land" : "_port"; // 배치가 다르니 페이지 수와 기본 페이지도 방향별로
        PAGES = "home_pages" + way + end;
        MAIN = "home_main" + way + end;
        OLD_MAIN = "home_main" + end;
        layoutKey = (landscape ? "home_layout_land" : "home_layout_port") + end;
    }

    int pages() {
        if (!prefs.has(PAGES)) { // 예전에는 두 방향이 함께 썼다. 이 방향의 배치에서 다시 센다
            int last = 0;
            for (JSONObject o : read(layoutKey)) last = Math.max(last, o.optInt("p", 0));
            return Math.min(30, last + 1);
        }
        try {
            return Math.max(1, Integer.parseInt(prefs.text(PAGES, "1")));
        } catch (NumberFormatException e) {
            return 1;
        }
    }

    /** 홈 버튼을 눌렀을 때 돌아가는 기본 페이지. */
    int main() {
        try {
            return Math.max(0, Integer.parseInt(prefs.text(MAIN, prefs.text(OLD_MAIN, "0"))));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    List<HomeItem> load(Map<String, AppEntry> apps) {
        List<HomeItem> out = new ArrayList<>();
        if (!prefs.has(ALL)) { // 이전 버전의 즐겨찾기를 앞에서부터 채운다
            if (!only) for (String id : prefs.ids("home_items")) out.add(new HomeItem(id));
        } else {
            Map<String, JSONObject> places = new HashMap<>();
            for (JSONObject o : read(layoutKey)) places.put(o.optString("k"), o);
            for (JSONObject o : read(ALL)) {
                HomeItem i = new HomeItem(o.optString("k"));
                JSONObject at = places.get(i.key);
                JSONObject size = at != null ? at : o;
                i.w = Math.max(1, size.optInt("w", 1));
                i.h = Math.max(1, size.optInt("h", 1));
                if (at != null) i.at(at.optInt("p", -1), at.optInt("x"), at.optInt("y"));
                out.add(i);
            }
        }
        for (HomeItem i : out) i.app = apps.get(i.key);
        return out;
    }

    void save(List<HomeItem> items, int pages, int main) {
        JSONArray array = new JSONArray();
        try {
            for (HomeItem i : items) {
                array.put(new JSONObject().put("k", i.key).put("p", i.page).put("x", i.x).put("y", i.y).put("w", i.w).put("h", i.h));
            }
        } catch (JSONException e) {
            Log.w("GalaxyHome", "Cannot save home", e);
            return;
        }
        prefs.putAll(ALL, array.toString(), layoutKey, array.toString(), PAGES, String.valueOf(pages), MAIN, String.valueOf(main));
    }

    private List<JSONObject> read(String key) {
        List<JSONObject> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs.text(key, "[]"));
            for (int i = 0; i < a.length(); i++) out.add(a.getJSONObject(i));
        } catch (JSONException e) {
            Log.w("GalaxyHome", "Broken home data", e);
        }
        return out;
    }
}
