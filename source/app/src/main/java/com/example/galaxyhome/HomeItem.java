package com.example.galaxyhome;

/** 홈 화면에 놓인 앱 또는 위젯 하나와 그 위치. */
final class HomeItem {
    static final String WIDGET = "widget:";

    final String key;
    AppEntry app;
    int page = -1, x, y, w = 1, h = 1;

    HomeItem(String key) { this.key = key; }

    static final String FOLDER = "folder:";

    boolean isFolder() { return key.startsWith(FOLDER); }
    String folderId() { return key.substring(FOLDER.length()); }

    static HomeItem of(AppEntry app) {
        HomeItem i = new HomeItem(app.isFolder() ? FOLDER + app.folderId : app.id);
        i.app = app;
        return i;
    }

    static HomeItem widget(int id) { return new HomeItem(WIDGET + id); }

    boolean isWidget() { return key.startsWith(WIDGET); }
    int widgetId() { return Integer.parseInt(key.substring(WIDGET.length())); }

    HomeItem copy() {
        HomeItem i = new HomeItem(key);
        i.app = app;
        i.at(page, x, y);
        i.w = w;
        i.h = h;
        return i;
    }

    void at(int page, int x, int y) {
        this.page = page;
        this.x = x;
        this.y = y;
    }

    boolean hits(int page, int x, int y, int w, int h) {
        return this.page == page && this.x < x + w && x < this.x + this.w && this.y < y + h && y < this.y + this.h;
    }
}
