package com.example.galaxyhome;

import android.content.ComponentName;
import android.content.pm.LauncherActivityInfo;
import android.os.UserHandle;

import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** 실행 가능한 앱 하나. 화면 스레드에서 시스템을 다시 조회하지 않도록 필요한 값을 미리 담아 둔다. */
final class AppEntry {
    private static final String CHOSUNG = "ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ";

    final String id;
    final ComponentName component;
    final String packageName;
    final UserHandle user;
    final String label;
    final long installTime;
    final boolean system;
    final LauncherActivityInfo info;
    final List<AppEntry> members; // 폴더일 때만 채워진다
    final String folderId;
    final int folderColor;
    private final String searchLabel;
    private final String searchChosung;

    AppEntry(LauncherActivityInfo info, long userSerial, boolean system) {
        this.info = info;
        this.members = Collections.emptyList();
        this.folderId = null;
        this.folderColor = 0;
        this.component = info.getComponentName();
        this.packageName = component.getPackageName();
        this.user = info.getUser();
        this.system = system;
        this.id = component.flattenToString() + "#" + userSerial;
        CharSequence raw = info.getLabel();
        this.label = raw == null || raw.length() == 0 ? packageName : raw.toString();
        this.installTime = info.getFirstInstallTime();
        this.searchLabel = normalize(label);
        this.searchChosung = chosung(searchLabel);
    }

    /** 앱스 화면에 앱과 나란히 놓이는 폴더. */
    AppEntry(FolderStore.Folder folder, List<AppEntry> members) {
        this.info = null;
        this.component = null;
        this.packageName = "";
        this.user = null;
        this.system = true;
        this.installTime = 0;
        this.members = members;
        this.folderId = folder.id;
        this.folderColor = folder.color;
        this.label = folder.name;
        StringBuilder key = new StringBuilder();
        for (AppEntry m : members) key.append(m.id);
        this.id = "folder:" + folder.id + ":" + folder.color + ":" + key.toString().hashCode();
        this.searchLabel = normalize(label);
        this.searchChosung = chosung(searchLabel);
    }

    boolean isFolder() { return folderId != null; }

    boolean matches(String normalizedQuery) {
        return searchLabel.contains(normalizedQuery) || searchChosung.contains(normalizedQuery);
    }

    static String normalize(String s) {
        StringBuilder out = new StringBuilder(s.toLowerCase(Locale.ROOT).replaceAll("\\s+", ""));
        for (int i = 0; i < out.length(); i++) { // 히라가나로 입력해도 가타카나 이름을 찾는다
            char ch = out.charAt(i);
            if (ch >= 0x3041 && ch <= 0x3096) out.setCharAt(i, (char) (ch + 0x60));
        }
        return out.toString();
    }

    /** "카카오톡"을 "ㅋㅋㅇㅌ"으로 바꿔 초성 검색에 쓴다. */
    static String chosung(String s) {
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            out.append(ch >= 0xAC00 && ch <= 0xD7A3 ? CHOSUNG.charAt((ch - 0xAC00) / 588) : ch);
        }
        return out.toString();
    }
}
