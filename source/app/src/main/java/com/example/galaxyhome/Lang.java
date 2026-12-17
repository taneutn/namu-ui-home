package com.example.galaxyhome;

import android.annotation.TargetApi;
import android.app.Activity;
import android.app.LocaleManager;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Build;
import android.os.LocaleList;

import java.util.Locale;

/** 앱 안에서 고른 언어. Android 13부터는 시스템의 앱별 언어 기능을 쓴다. */
final class Lang {
    private static final String KEY = "language";
    static final String[] TAGS = {"", "ko", "ja"}; // 첫 번째는 시스템 언어

    private Lang() { }

    static int selected(Context c) {
        String tag = Build.VERSION.SDK_INT >= 33 ? system(c) : new Prefs(c).text(KEY, "");
        for (int i = 1; i < TAGS.length; i++) if (tag.startsWith(TAGS[i])) return i;
        return 0;
    }

    @TargetApi(33)
    private static String system(Context c) {
        return c.getSystemService(LocaleManager.class).getApplicationLocales().toLanguageTags();
    }

    static void select(Activity a, int index) {
        if (index == selected(a)) return;
        if (Build.VERSION.SDK_INT >= 33) choose(a, TAGS[index]);
        else {
            new Prefs(a).putAll(KEY, TAGS[index]);
            a.recreate();
        }
    }

    @TargetApi(33)
    private static void choose(Context c, String tag) {
        c.getSystemService(LocaleManager.class).setApplicationLocales(
                tag.isEmpty() ? LocaleList.getEmptyLocaleList() : LocaleList.forLanguageTags(tag));
    }

    /** Android 12 이하에서 화면과 알림 문구에 고른 언어를 입힌다. */
    static Context wrap(Context base) {
        if (Build.VERSION.SDK_INT >= 33) return base;
        String tag = new Prefs(base).text(KEY, "");
        if (tag.isEmpty()) return base;
        Configuration c = new Configuration(base.getResources().getConfiguration());
        c.setLocale(Locale.forLanguageTag(tag));
        return base.createConfigurationContext(c);
    }
}
