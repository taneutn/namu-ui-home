package com.example.galaxyhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.widget.Toast;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;

/**
 * GitHub에 올린 새 버전을 확인하고 설치한다. 내려받은 파일의 지문을 대조하고,
 * 서명이 다른 파일은 안드로이드가 설치를 거부한다.
 */
final class Updater {
    static final String AUTO = "auto_update", LAST = "last_update_check", SKIPPED = "skipped_update";
    private static final String BASE = "https://raw.githubusercontent.com/taneutn/namu-ui-home/main/";
    private static final String TAG = "GalaxyHome";
    private static final long INTERVAL = 60 * 60 * 1000L;
    private static final int MAX_APK = 100 * 1024 * 1024;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static boolean busy;

    private Updater() { }

    /** 홈 화면이 보일 때 부른다. 6시간에 한 번만 조용히 확인한다. */
    static void checkQuietly(Activity a, Prefs prefs) {
        if (!prefs.flag(AUTO, true)) return;
        long last;
        try {
            last = Long.parseLong(prefs.text(LAST, "0"));
        } catch (NumberFormatException e) {
            last = 0;
        }
        long now = System.currentTimeMillis();
        if (now - last < INTERVAL && now >= last) return;
        check(a, prefs, false);
    }

    static void check(Activity a, Prefs prefs, boolean asked) {
        if (busy) return;
        busy = true;
        if (asked) toast(a, R.string.update_checking);
        new Thread(() -> {
            JSONObject found = null;
            try {
                found = new JSONObject(new String(read(BASE + "update.json?" + System.currentTimeMillis(), 64 * 1024), "UTF-8"));
                prefs.putAll(LAST, String.valueOf(System.currentTimeMillis()));
            } catch (IOException | JSONException | RuntimeException e) {
                Log.w(TAG, "Update check failed", e);
            }
            JSONObject info = found;
            MAIN.post(() -> {
                busy = false;
                if (a.isFinishing() || a.isDestroyed()) return;
                if (info == null) {
                    if (asked) toast(a, R.string.update_failed);
                } else if (info.optLong("versionCode") > installed(a)) {
                    if (asked || !info.optString("versionCode").equals(prefs.text(SKIPPED, ""))) offer(a, prefs, info);
                }
                else if (asked) toast(a, R.string.update_none);
            });
        }).start();
    }

    @SuppressWarnings("deprecation")
    private static long installed(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return Long.MAX_VALUE;
        }
    }

    /** "나중에"를 고른 버전은 다시 묻지 않는다. 설정에서 직접 확인하거나 더 새 버전이 나오면 다시 보여준다. */
    private static void offer(Activity a, Prefs prefs, JSONObject info) {
        boolean light = a.getResources().getBoolean(R.bool.light_bars);
        Ui.show(new AlertDialog.Builder(a, light ? android.R.style.Theme_DeviceDefault_Light_Dialog_Alert : android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(a.getString(R.string.update_title, info.optString("versionName")))
                .setMessage(info.optString("notes_" + a.getResources().getConfiguration().getLocales().get(0).getLanguage(), info.optString("notes")))
                .setNegativeButton(R.string.later, (d, w) -> prefs.putAll(SKIPPED, info.optString("versionCode")))
                .setPositiveButton(R.string.update_now, (d, w) -> start(a, info)));
    }

    private static void start(Activity a, JSONObject info) {
        if (!a.getPackageManager().canRequestPackageInstalls()) { // 처음 한 번 "이 출처 허용"이 필요하다
            Toast.makeText(a, R.string.update_allow, Toast.LENGTH_LONG).show();
            try {
                a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.getPackageName())));
            } catch (RuntimeException e) {
                Log.w(TAG, "No install settings", e);
            }
            return;
        }
        if (busy) return;
        busy = true;
        Context app = a.getApplicationContext();
        toast(app, R.string.update_downloading);
        new Thread(() -> {
            boolean ok = false;
            File apk = new File(app.getCacheDir(), "update.apk");
            try {
                download(info.getString("apk"), apk, info.getString("sha256"));
                install(app, apk);
                ok = true;
            } catch (IOException | JSONException | GeneralSecurityException | RuntimeException e) {
                Log.w(TAG, "Update failed", e);
            }
            if (!apk.delete()) Log.w(TAG, "Cannot delete download");
            boolean done = ok;
            MAIN.post(() -> {
                busy = false;
                if (!done) toast(app, R.string.update_failed);
            });
        }).start();
    }

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setUseCaches(false);
        c.setRequestProperty("Cache-Control", "no-cache"); // CDN이 묵은 update.json을 돌려주지 않게 한다
        if (c.getResponseCode() != 200) {
            int code = c.getResponseCode();
            c.disconnect();
            throw new IOException("HTTP " + code);
        }
        return c;
    }

    private static byte[] read(String url, int limit) throws IOException {
        HttpURLConnection c = open(url);
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            for (int n; (n = in.read(b)) > 0; ) {
                out.write(b, 0, n);
                if (out.size() > limit) throw new IOException("Too large");
            }
            return out.toByteArray();
        } finally {
            c.disconnect();
        }
    }

    private static void download(String name, File to, String sha256) throws IOException, GeneralSecurityException {
        if (!name.matches("[A-Za-z0-9._/-]+") || name.contains("..")) throw new IOException("Bad file name");
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        HttpURLConnection c = open(BASE + name);
        try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(to)) {
            byte[] b = new byte[65536];
            long total = 0;
            for (int n; (n = in.read(b)) > 0; ) {
                total += n;
                if (total > MAX_APK) throw new IOException("Too large");
                digest.update(b, 0, n);
                out.write(b, 0, n);
            }
        } finally {
            c.disconnect();
        }
        StringBuilder hex = new StringBuilder();
        for (byte x : digest.digest()) hex.append(String.format("%02x", x));
        if (!hex.toString().equalsIgnoreCase(sha256)) throw new IOException("Checksum mismatch");
    }

    private static void install(Context c, File apk) throws IOException {
        PackageInstaller installer = c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams p = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        p.setAppPackageName(c.getPackageName());
        // 이 앱이 스스로 설치한 뒤부터는 확인 창 없이 업데이트될 수 있다
        if (Build.VERSION.SDK_INT >= 31) p.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
        int id = installer.createSession(p);
        try (PackageInstaller.Session s = installer.openSession(id)) {
            try (InputStream in = new FileInputStream(apk); OutputStream out = s.openWrite("app", 0, apk.length())) {
                byte[] b = new byte[65536];
                for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
                s.fsync(out);
            }
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            s.commit(PendingIntent.getBroadcast(c, id, new Intent(c, UpdateReceiver.class), flags).getIntentSender());
        } catch (IOException | RuntimeException e) {
            installer.abandonSession(id);
            throw e;
        }
    }

    static void toast(Context c, int text) { Toast.makeText(c.getApplicationContext(), Lang.wrap(c.getApplicationContext()).getString(text), Toast.LENGTH_SHORT).show(); }
}
