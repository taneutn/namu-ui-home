package com.example.galaxyhome;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.os.Handler;
import android.os.Looper;
import android.os.UserHandle;
import android.os.UserManager;
import android.util.Log;

import java.text.CollationKey;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 앱 목록을 백그라운드에서 읽고, 설치·삭제·업데이트를 감지해 화면에 알린다. */
final class AppRepository {
    interface Listener { void onAppsChanged(); }

    private static final String TAG = "GalaxyHome";
    private static AppRepository instance;

    private final Context context;
    private final LauncherApps launcherApps;
    private final UserManager userManager;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Runnable reload = this::load;
    private final IconCache icons;
    private Listener listener;
    private List<AppEntry> byName = Collections.emptyList();
    private List<AppEntry> byInstall = Collections.emptyList();
    private boolean loaded;
    private Locale locale;

    static synchronized AppRepository get(Context c) {
        if (instance == null) instance = new AppRepository(c.getApplicationContext());
        return instance;
    }

    private AppRepository(Context c) {
        context = c;
        launcherApps = c.getSystemService(LauncherApps.class);
        userManager = c.getSystemService(UserManager.class);
        icons = new IconCache(c);
        launcherApps.registerCallback(new LauncherApps.Callback() {
            @Override public void onPackageRemoved(String p, UserHandle u) { changed(p); }
            @Override public void onPackageAdded(String p, UserHandle u) { changed(p); }
            @Override public void onPackageChanged(String p, UserHandle u) { changed(p); }
            @Override public void onPackagesAvailable(String[] ps, UserHandle u, boolean r) { changed(ps); }
            @Override public void onPackagesUnavailable(String[] ps, UserHandle u, boolean r) { changed(ps); }
        }, main);
    }

    private void changed(String... packages) {
        for (String p : packages) icons.evict(p);
        main.removeCallbacks(reload);
        main.postDelayed(reload, 250);
    }

    IconCache icons() { return icons; }
    boolean loaded() { return loaded; }
    List<AppEntry> apps(int sort) { return sort == Prefs.SORT_INSTALL ? byInstall : byName; }

    void attach(Listener l) {
        listener = l;
        if (!loaded || !Locale.getDefault().equals(locale)) load();
    }

    void detach(Listener l) {
        if (listener == l) listener = null;
    }

    private void load() {
        locale = Locale.getDefault();
        final Locale sortLocale = locale;
        worker.execute(() -> {
            List<AppEntry> found = query();
            Collator collator = Collator.getInstance(sortLocale);
            Map<AppEntry, CollationKey> keys = new HashMap<>();
            for (AppEntry e : found) keys.put(e, collator.getCollationKey(e.label));
            List<AppEntry> name = new ArrayList<>(found);
            name.sort((a, b) -> {
                int c = keys.get(a).compareTo(keys.get(b));
                return c != 0 ? c : a.id.compareTo(b.id);
            });
            List<AppEntry> install = new ArrayList<>(name);
            install.sort((a, b) -> Long.compare(b.installTime, a.installTime)); // 안정 정렬: 같은 시각이면 이름순
            main.post(() -> {
                byName = Collections.unmodifiableList(name);
                byInstall = Collections.unmodifiableList(install);
                loaded = true;
                if (listener != null) listener.onAppsChanged();
            });
        });
    }

    private List<AppEntry> query() {
        List<AppEntry> out = new ArrayList<>();
        for (UserHandle user : userManager.getUserProfiles()) {
            try {
                long serial = userManager.getSerialNumberForUser(user);
                for (LauncherActivityInfo info : launcherApps.getActivityList(null, user)) {
                    ApplicationInfo ai = info.getApplicationInfo();
                    if (context.getPackageName().equals(ai.packageName)) continue;
                    out.add(new AppEntry(info, serial, (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0));
                }
            } catch (RuntimeException e) { // 잠긴 업무 프로필 등은 건너뛴다
                Log.w(TAG, "Cannot list apps for " + user, e);
            }
        }
        return out;
    }
}
