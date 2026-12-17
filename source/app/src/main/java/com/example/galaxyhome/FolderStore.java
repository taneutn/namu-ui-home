package com.example.galaxyhome;

import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** 폴더 저장소. 앱스 화면과 홈 화면의 폴더는 따로 관리한다. */
final class FolderStore {
    static final int DEFAULT_COLOR = 0xB0101114;
    static final int[] COLORS = {DEFAULT_COLOR, 0xFF0B57A8, 0xFF0D8A8A, 0xFF5FA88F, 0xFF6B4FD8, 0xFFC8453F, 0xFFD9902F};

    static final class Folder {
        String id, name;
        int color = DEFAULT_COLOR;
        final List<String> apps = new ArrayList<>();
    }

    static final String DRAWER = "folders", HOME = "home_folders", HOME_ONLY = "home_folders_only";

    private final Prefs prefs;
    private final String key;
    final List<Folder> folders = new ArrayList<>();

    FolderStore(Prefs prefs, String key) {
        this.prefs = prefs;
        this.key = key;
        try {
            JSONArray all = new JSONArray(prefs.text(key, "[]"));
            for (int i = 0; i < all.length(); i++) {
                JSONObject o = all.getJSONObject(i);
                Folder f = new Folder();
                f.id = o.getString("id");
                f.name = o.optString("name");
                f.color = o.optInt("color", DEFAULT_COLOR);
                JSONArray apps = o.getJSONArray("apps");
                for (int k = 0; k < apps.length(); k++) f.apps.add(apps.getString(k));
                folders.add(f);
            }
        } catch (JSONException e) {
            Log.w("GalaxyHome", "Broken folders", e);
        }
    }

    /** 홈 화면의 폴더. '홈 화면만 사용'은 배치처럼 폴더도 따로 기억한다. */
    static FolderStore home(Prefs prefs) {
        if (!prefs.flag(Prefs.HOME_ONLY, false)) return new FolderStore(prefs, HOME);
        boolean first = !prefs.has(HOME_ONLY);
        FolderStore own = new FolderStore(prefs, HOME_ONLY);
        if (first) { // 함께 쓰던 예전 버전에서, 이 배치에 놓여 있던 폴더만 옮겨 온다
            String placed = prefs.text("home_all_only", "");
            for (Folder f : new FolderStore(prefs, HOME).folders) if (placed.contains("\"" + HomeItem.FOLDER + f.id + "\"")) own.folders.add(f);
            own.save();
        }
        return own;
    }

    void save() {
        JSONArray all = new JSONArray();
        try {
            for (Folder f : folders) {
                all.put(new JSONObject().put("id", f.id).put("name", f.name).put("color", f.color).put("apps", new JSONArray(f.apps)));
            }
        } catch (JSONException e) {
            Log.w("GalaxyHome", "Cannot save folders", e);
            return;
        }
        prefs.putAll(key, all.toString());
    }

    Folder create(String name) {
        Folder f = new Folder();
        f.id = Long.toString(System.currentTimeMillis(), 36);
        f.name = name;
        folders.add(f);
        return f;
    }

    Folder byId(String id) {
        for (Folder f : folders) if (f.id.equals(id)) return f;
        return null;
    }

    Folder holding(String app) {
        for (Folder f : folders) if (f.apps.contains(app)) return f;
        return null;
    }

    /** 앱은 한 폴더에만 들어간다. 비게 된 폴더는 없앤다. */
    void move(String app, Folder to) {
        for (Folder f : folders) f.apps.remove(app);
        if (to != null) to.apps.add(app);
        folders.removeIf(f -> f.apps.isEmpty());
        save();
    }
}
