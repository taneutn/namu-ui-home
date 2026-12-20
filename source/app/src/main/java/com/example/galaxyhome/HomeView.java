package com.example.galaxyhome;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** 시계, 즐겨찾기 페이지, 검색 버튼, 하단 독. */
final class HomeView extends LinearLayout {
    static final float EDIT_SCALE = 0.78f;

    static int dockMax(Context c) { return Ui.tablet(c) ? 8 : 5; }

    interface Host extends AppCell.Actions {
        void searchTapped();
        void micTapped();
        void widgetMenu(HomeItem item, WidgetFrame frame);
        View widgetView(HomeItem item);
        void openApps();
        void homeChanged();
        void editPageChanged();
        void editTapped();
        /** 편집 모드에서 앱을 탭했을 때: 여러 개 고르기. */
        void selectToggled(HomeItem item);
        void pageHeld(View card, int page);
    }

    private final Host host;
    private final IconCache icons;
    private final TextClock time, date;
    private final TextView hint;
    private final ViewPager2 pager;
    private final PageDots dots;
    private final LinearLayout search;
    private final FrameLayout dock;
    private final Pages pages = new Pages();
    private int columns;
    private int userRows;
    private List<HomeItem> saved = new ArrayList<>(); // 저장된 배치
    private List<HomeItem> items = new ArrayList<>(); // 지금 그리드에 맞춘 배치
    private List<HomeItem> planned;
    private final java.util.Map<String, int[]> spots = new java.util.HashMap<>();
    private String justDropped = "";
    private boolean editing, opened, resizing;
    private int side, mainPage, savedPages = 1, pageCount = 1, pagesBefore;
    private List<AppEntry> dockApps = new ArrayList<>();
    private int rows = 4;
    private boolean dark;
    private final Set<PageView> bound = new HashSet<>();
    private AppEntry dragged;
    private HomeItem dragItem;
    private List<AppEntry> dockBefore;
    private int dragEdge, slot = -1;
    private final Runnable flip = this::flipPage;

    HomeView(Context c, IconCache icons, Host host) {
        super(c);
        this.host = host;
        this.icons = icons;
        setOrientation(VERTICAL);
        setClipChildren(false);
        columns = Ui.columns(c);

        time = new TextClock(c);
        time.setFormat24Hour("HH:mm");
        time.setFormat12Hour("h:mm");
        time.setTextSize(Ui.tablet(c) ? 84 : 68);
        time.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        time.setIncludeFontPadding(false);
        time.setGravity(Gravity.CENTER);
        LayoutParams tp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        tp.topMargin = Ui.dp(c, 36);
        addView(time, tp);

        date = new TextClock(c);
        String pattern = DateFormat.getBestDateTimePattern(getResources().getConfiguration().getLocales().get(0), "MMMMdEEEE");
        date.setFormat24Hour(pattern);
        date.setFormat12Hour(pattern);
        date.setTextSize(Ui.tablet(c) ? 18 : 15);
        date.setTypeface(Ui.medium());
        date.setGravity(Gravity.CENTER);
        date.setPadding(0, Ui.dp(c, 6), 0, Ui.dp(c, 20));
        addView(date, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        FrameLayout middle = new FrameLayout(c);
        setPadding(0, 0, 0, 0);
        pager = new ViewPager2(c);
        pager.setAdapter(pages);
        SlowPaging.apply(pager);
        ((RecyclerView) pager.getChildAt(0)).setItemAnimator(null); // 페이지를 옮기는 움직임은 직접 그린다
        pager.setClipChildren(false);
        pager.setPageTransformer((page, at) -> { // 끄는 동안 옆 페이지가 가장자리에 살짝 보인다
                if (held != null) page.setTranslationX(gapFor(at));
                else page.setTranslationX(dragItem == null ? 0 : -Math.max(-1, Math.min(1, at)) * Ui.dp(c, 30));
        });
        ((ViewGroup) pager.getChildAt(0)).setClipChildren(false);
        middle.setClipChildren(false);
        middle.addView(pager, new FrameLayout.LayoutParams(-1, -1));
        hint = Ui.text(c, c.getString(R.string.home_hint), 14, 0xFFFFFFFF);
        hint.setGravity(Gravity.CENTER);
        hint.setLineSpacing(Ui.dp(c, 4), 1);
        hint.setVisibility(GONE);
        middle.addView(hint, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        addView(middle, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
        middle.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (b - t == ob - ot && r - l == or - ol) return;
            rows = userRows > 0 ? userRows : Math.max(1, (b - t) / (Ui.cellHeight(c) - Ui.dp(c, 6)));
            post(this::arrange);
        });

        dots = new PageDots(c);
        addView(dots, new LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(c, 22)));
        pager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override public void onPageScrolled(int position, float offset, int px) { dots.position(position + offset); }
            @Override public void onPageSelected(int position) { 
                if (editing) host.editPageChanged();
                for (PageView page : bound) page.invalidate();
            }
        });

        search = new LinearLayout(c);
        search.setGravity(Gravity.CENTER_VERTICAL);
        search.setPadding(Ui.dp(c, 16), 0, Ui.dp(c, 4), 0);
        search.setOnTouchListener((v, e) -> {
            int action = e.getActionMasked(), base = Ui.searchWidth(c);
            if (action == android.view.MotionEvent.ACTION_DOWN) {
                Ui.animateWidth(v, Ui.searchWide(c), Ui.BASE);
            } else if (action == android.view.MotionEvent.ACTION_UP || action == android.view.MotionEvent.ACTION_CANCEL) {
                v.postDelayed(() -> Ui.animateWidth(v, base, Ui.BASE), 360); // 짧게 눌러도 늘어나는 모습이 보이게 한다
            }
            return false;
        });
        search.setBackground(Ui.glass(c, Ui.SEARCH_COLOR, Ui.searchHeight(c) / 2f));
        ImageView glass = new ImageView(c);
        glass.setImageResource(R.drawable.ic_search);
        search.addView(glass, new LayoutParams(Ui.dp(c, 20), Ui.dp(c, 20)));
        TextView label = Ui.text(c, c.getString(R.string.search), 16, 0xE6FFFFFF);
        label.setPadding(Ui.dp(c, 8), 0, 0, 0);
        search.addView(label, new LayoutParams(0, -2, 1));
        ImageView mic = new ImageView(c);
        mic.setImageResource(R.drawable.ic_mic);
        mic.setScaleType(ImageView.ScaleType.CENTER);
        mic.setContentDescription(c.getString(R.string.voice));
        mic.setOnClickListener(v -> host.micTapped());
        search.addView(mic, new LayoutParams(Ui.dp(c, 40), Ui.dp(c, 40)));
        search.setOnClickListener(v -> host.searchTapped());
        LayoutParams sp = new LayoutParams(Ui.searchWidth(c), Ui.searchHeight(c));
        sp.gravity = Gravity.CENTER_HORIZONTAL;
        sp.topMargin = Ui.dp(c, 4);
        addView(search, sp);

        dock = new FrameLayout(c);
        LayoutParams dp = new LayoutParams(LayoutParams.MATCH_PARENT, Ui.iconSize(c) + Ui.dp(c, 26));
        dp.topMargin = Ui.dp(c, 6);
        dp.bottomMargin = Ui.dp(c, 8);
        addView(dock, dp);
        tone(false);
    }

    /** 좌우 여백. 페이지 자체는 화면 폭을 다 쓰므로 넘길 때 가장자리가 잘리지 않는다. */
    void side(int px) {
        if (side == px) return;
        side = px;
        LayoutParams lp = (LayoutParams) dock.getLayoutParams();
        lp.leftMargin = lp.rightMargin = px;
        dock.requestLayout();
        post(this::arrange);
    }

    void show(List<HomeItem> items, int pageCount, int mainPage, List<AppEntry> dockApps, boolean showSearch, boolean showClock, int userColumns, int userRows) {
        columns = userColumns > 0 ? userColumns : Ui.columns(getContext());
        this.userRows = userRows;
        rows = userRows > 0 ? userRows : Math.max(1, pager.getHeight() / (Ui.cellHeight(getContext()) - Ui.dp(getContext(), 6)));
        saved = items;
        savedPages = pageCount;
        this.mainPage = mainPage;
        this.dockApps = new ArrayList<>(dockApps);
        search.setVisibility(showSearch ? VISIBLE : GONE);
        time.setVisibility(showClock ? VISIBLE : GONE);
        date.setVisibility(showClock ? VISIBLE : GONE);
        arrange();
    }

    List<HomeItem> items() { return items; }
    List<AppEntry> dock() { return dockApps; }
    int pageCount() { return pageCount; }
    int columns() { return columns; }
    int rows() { return rows; }
    int cellWidth() { return Math.max(1, (pager.getWidth() - side * 2) / columns); }
    int cellHeight() { return Math.max(1, pager.getHeight() / rows); }

    void tone(boolean darkText) {
        dark = darkText;
        int color = darkText ? 0xFF1B1C1F : 0xFFFFFFFF;
        for (TextView t : new TextView[]{time, date, hint}) {
            t.setTextColor(color);
            t.setShadowLayer(darkText ? 0 : Ui.dp(getContext(), 4), 0, Ui.dp(getContext(), 1), 0x40000000);
        }
        dots.color(color);
        pages.notifyDataSetChanged();
    }

    void firstPage(boolean smooth) { pager.setCurrentItem(mainPage, smooth); }

    // ---- 편집 모드 ----

    boolean editing() { return editing; }
    int mainPage() { return mainPage; }
    int currentPage() { return pager.getCurrentItem(); }
    boolean onNewPage() { return pager.getCurrentItem() >= pageCount; }
    boolean currentEmpty() { return emptyPage(pager.getCurrentItem()); }

    void edit(boolean on) {
        if (editing == on) return;
        if (!on && onNewPage()) pager.setCurrentItem(pageCount - 1, false);
        editing = on;
        pages.notifyDataSetChanged();
        updateDots();
        float scale = on ? EDIT_SCALE : 1f, alpha = on ? 0f : 1f;
        pager.animate().scaleX(scale).scaleY(scale).setDuration(Ui.BASE).setInterpolator(Ui.EASE).start();
        for (View v : new View[]{time, date, search, dock, hint}) {
            v.animate().alpha(alpha).setDuration(Ui.FAST).setInterpolator(Ui.EASE).start();
            v.setEnabled(!on);
        }
    }

    // ---- 편집 모드에서 페이지 옮기기: 들어 올린 카드를 놓으면, 가운데 있던 페이지가 반대쪽으로 비켜난다 ----

    private List<HomeItem> held; // 들어 올린 페이지에 있던 것들
    private int heldFrom;
    private boolean heldMain, gapRight;

    void liftPage(int page) {
        held = new ArrayList<>();
        heldFrom = page;
        heldMain = mainPage == page;
        for (HomeItem i : items) if (i.page == page) held.add(i);
        items.removeAll(held);
        for (HomeItem i : items) if (i.page > page) i.page--;
        if (mainPage > page || mainPage == pageCount - 1) mainPage = Math.max(0, mainPage - 1);
        pageCount--;
        gapRight = page > 0 && page >= pageCount; // 마지막 페이지를 들면 앞 페이지의 오른쪽이 원래 자리
        int show = Math.min(page, pageCount - 1);
        pages.notifyDataSetChanged();
        updateDots();
        pager.setCurrentItem(show, false);
        pager.post(() -> shiftPages(true));
    }

    /** x는 떠 있는 카드의 가운데. 화면 가운데를 기준으로 어느 쪽에 끼워 넣을지 정한다. */
    void hoverPage(float x) {
        if (held == null) return;
        float middle = getWidth() / 2f, dead = getWidth() * 0.03f;
        boolean right = x > middle + dead || (x >= middle - dead && gapRight);
        if (right != gapRight) {
            gapRight = right;
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            shiftPages(true);
        }
        scheduleFlip(x > getWidth() * 0.74f ? 1 : x < getWidth() * 0.26f ? -1 : 0);
    }

    int dropPage(boolean cancelled) {
        if (held == null) return pager.getCurrentItem();
        scheduleFlip(0);
        int at = cancelled ? heldFrom : Math.min(pageCount, pager.getCurrentItem() + (gapRight ? 1 : 0));
        for (HomeItem i : items) if (i.page >= at) i.page++;
        for (HomeItem i : held) i.page = at;
        items.addAll(held);
        if (heldMain) mainPage = at;
        else if (mainPage >= at) mainPage++;
        pageCount++;
        held = null;
        commit();
        pager.setCurrentItem(at, false);
        pager.post(pager::requestTransform);
        return at;
    }

    private float gapFor(float at) {
        float gap = pager.getWidth() * 0.2f;
        return gapRight ? (at < 0.5f ? -gap : gap) : (at > -0.5f ? gap : -gap);
    }

    private void shiftPages(boolean smooth) {
        if (held == null) return;
        for (PageView page : bound) {
            float to = gapFor(page.index - pager.getCurrentItem());
            page.animate().cancel();
            if (smooth) page.animate().translationX(to).setDuration(Ui.BASE).setInterpolator(Ui.EASE).start();
            else page.setTranslationX(to);
        }
    }

    void makeMain() {
        if (onNewPage()) return;
        mainPage = pager.getCurrentItem();
        updateDots();
        host.homeChanged();
    }

    private void updateDots() {
        boolean extra = editing || dragItem != null;
        dots.count(pageCount + (extra ? 1 : 0));
        dots.editing(mainPage, extra);
    }

    /** 편집 중에는 숨겨진 독과 검색창이 눌리지 않게 한다. */
    @Override public boolean onInterceptTouchEvent(android.view.MotionEvent e) {
        if (!editing) return false;
        FrameLayout middle = (FrameLayout) pager.getParent();
        return e.getY() < middle.getTop() || e.getY() > middle.getBottom();
    }


    boolean has(String key) {
        for (HomeItem i : items) if (i.key.equals(key)) return true;
        return false;
    }

    private static boolean visible(HomeItem i) { return i.isWidget() || i.app != null; }

    // ---- 배치 ----

    /** 저장된 위치를 지금 그리드에 맞춘다. 벗어나거나 겹치는 것은 빈칸으로 옮긴다. */
    private void arrange() {
        if (pager.getHeight() <= 0 || dragItem != null || held != null) return;
        List<HomeItem> out = new ArrayList<>(), waiting = new ArrayList<>();
        pageCount = savedPages;
        for (HomeItem original : saved) {
            HomeItem i = original.copy();
            if (!visible(i)) { // 업데이트 중인 앱 등은 자리만 기억한다
                out.add(i);
                continue;
            }
            i.w = Math.min(i.w, columns);
            i.h = Math.min(i.h, rows);
            if (i.page >= 0 && i.page < 30 && free(out, i.page, i.x, i.y, i.w, i.h)) {
                out.add(i);
                pageCount = Math.max(pageCount, i.page + 1);
            } else waiting.add(i);
        }
        for (HomeItem i : waiting) {
            putAnywhere(out, i, 0);
            out.add(i);
        }
        items = out;
        mainPage = Math.min(mainPage, pageCount - 1);
        refresh();
        if (!opened && !saved.isEmpty()) { // 처음 열 때는 기본 페이지부터
            opened = true;
            pager.setCurrentItem(mainPage, false);
        }
    }

    private boolean free(List<HomeItem> all, int page, int x, int y, int w, int h) {
        if (x < 0 || y < 0 || x + w > columns || y + h > rows) return false;
        for (HomeItem i : all) if (visible(i) && i.hits(page, x, y, w, h)) return false;
        return true;
    }

    private boolean putOn(List<HomeItem> all, HomeItem item, int page, int nearX, int nearY) {
        int bestX = -1, bestY = -1, best = Integer.MAX_VALUE;
        for (int y = 0; y + item.h <= rows; y++) {
            for (int x = 0; x + item.w <= columns; x++) {
                int distance = nearX < 0 ? y * columns + x : Math.abs(x - nearX) + Math.abs(y - nearY);
                if (distance < best && free(all, page, x, y, item.w, item.h)) {
                    best = distance;
                    bestX = x;
                    bestY = y;
                }
            }
        }
        if (bestX < 0) return false;
        item.at(page, bestX, bestY);
        return true;
    }

    private void putAnywhere(List<HomeItem> all, HomeItem item, int from) {
        for (int p = from; p < pageCount; p++) if (putOn(all, item, p, -1, -1)) return;
        for (int p = 0; p < Math.min(from, pageCount); p++) if (putOn(all, item, p, -1, -1)) return;
        item.at(pageCount++, 0, 0);
    }

    /** 자동 정렬: 앱과 폴더는 순서를 지키며 차곡차곡 옮기고, 위젯은 제자리에 둔다. */
    void tidy(boolean bottomUp) {
        if (pager.getHeight() <= 0 || dragItem != null || held != null) return;
        List<HomeItem> movable = new ArrayList<>();
        for (HomeItem i : items) if (visible(i) && !i.isWidget()) movable.add(i);
        movable.sort((a, b) -> a.page != b.page ? Integer.compare(a.page, b.page)
                : a.y != b.y ? Integer.compare(a.y, b.y) : Integer.compare(a.x, b.x));
        List<HomeItem> out = new ArrayList<>();
        for (HomeItem i : items) if (!visible(i) || i.isWidget()) out.add(i);
        for (HomeItem i : movable) {
            boolean placed = false;
            for (int p = 0; p < pageCount && !placed; p++) placed = tidySpot(out, i, p, bottomUp);
            if (!placed) { // 다 찼으면 새 페이지를 만든다
                pageCount++;
                tidySpot(out, i, pageCount - 1, bottomUp);
            }
            out.add(i);
        }
        while (pageCount > 1) { // 비어 있는 마지막 페이지는 없앤다
            boolean keep = false;
            for (HomeItem i : out) if (i.page == pageCount - 1) { keep = true; break; }
            if (keep) break;
            pageCount--;
        }
        items = out;
        mainPage = Math.min(mainPage, pageCount - 1);
        commit();
        if (pager.getCurrentItem() >= pageCount) pager.setCurrentItem(mainPage, false);
    }

    /** page에서 위에서부터 또는 아래에서부터 빈칸을 찾아 넣는다. */
    private boolean tidySpot(List<HomeItem> all, HomeItem item, int page, boolean bottomUp) {
        for (int step = 0; step < rows; step++) {
            int y = bottomUp ? rows - 1 - step : step;
            for (int x = 0; x + item.w <= columns; x++) {
                if (free(all, page, x, y, item.w, item.h)) {
                    item.at(page, x, y);
                    return true;
                }
            }
        }
        return false;
    }

    /** 선택 표시를 다시 그린다. */
    void selectionChanged() {
        for (PageView page : bound) for (int i = 0; i < page.getChildCount(); i++) page.getChildAt(i).invalidate();
    }

    private void commit() {
        saved = new ArrayList<>(items);
        savedPages = pageCount;
        refresh();
        host.homeChanged();
    }

    /** 지금 보고 있는 페이지부터 빈칸을 찾아 넣고 그 페이지로 간다. */
    void add(HomeItem item) {
        item.w = Math.max(1, Math.min(item.w, columns));
        item.h = Math.max(1, Math.min(item.h, rows));
        int here = Math.min(pageCount - 1, pager.getCurrentItem());
        // 위젯은 보고 있는 페이지의 가운데에서 가장 가까운 빈 자리에 놓는다
        if (!item.isWidget() || !putOn(items, item, here, (columns - item.w) / 2, (rows - item.h) / 2)) putAnywhere(items, item, here);
        items.add(item);
        commit();
        post(() -> pager.setCurrentItem(item.page, true));
    }

    void remove(String key) {
        items.removeIf(i -> i.key.equals(key));
        commit();
    }

    /** 테두리를 끌어 바꾼 크기. 다른 것과 겹치면 바꾸지 않는다. */
    boolean stretch(HomeItem item, int x, int y, int w, int h) {
        if (w < 1 || h < 1) return false;
        List<HomeItem> others = new ArrayList<>(items);
        others.removeIf(i -> i.key.equals(item.key));
        if (!free(others, item.page, x, y, w, h)) return false;
        item.at(item.page, x, y);
        item.w = w;
        item.h = h;
        others.add(item);
        items = others;
        commit();
        return true;
    }

    android.graphics.Rect boundsOf(HomeItem item) {
        FrameLayout middle = (FrameLayout) pager.getParent();
        int x = middle.getLeft() + side + item.x * cellWidth(), y = middle.getTop() + item.y * cellHeight();
        return new android.graphics.Rect(x, y, x + item.w * cellWidth(), y + item.h * cellHeight());
    }

    void addPage() {
        pageCount++;
        commit();
        post(() -> pager.setCurrentItem(pageCount - 1, true));
    }

    boolean canRemovePage() { return pageCount > 1 && !onNewPage(); }

    private boolean emptyPage(int page) {
        for (HomeItem i : items) if (visible(i) && i.page == page) return false;
        return true;
    }

    /** 지금 페이지를 안에 든 것과 함께 지우고, 지워진 항목을 돌려준다. */
    List<HomeItem> removePage() {
        int page = pager.getCurrentItem();
        List<HomeItem> gone = new ArrayList<>();
        if (!canRemovePage()) return gone;
        for (HomeItem i : items) if (i.page == page) gone.add(i);
        items.removeAll(gone);
        if (mainPage > page || mainPage == pageCount - 1) mainPage = Math.max(0, mainPage - 1);
        for (HomeItem i : items) if (i.page > page) i.page--;
        pageCount--;
        commit();
        return gone;
    }

    private void refresh() {
        boolean any = false;
        for (HomeItem i : items) any |= visible(i);
        hint.setVisibility(any || pageCount > 1 ? GONE : VISIBLE);
        pages.notifyDataSetChanged();
        updateDots();
        drawDock();
    }

    private void drawDock() {
        dock.removeAllViews();
        int extra = Ui.appsButton ? 1 : 0;
        if (dockApps.isEmpty() && extra == 0) return;
        CellGrid row = CellGrid.centeredRow(getContext(), dockApps.size() + extra);
        for (AppEntry app : dockApps) {
            AppCell cell = new AppCell(getContext(), false, host);
            cell.bind(app, icons);
            cell.ghost(app == dragged);
            row.addView(cell);
        }
        if (extra == 1) { // 독 맨 끝의 앱스 버튼
            FrameLayout cell = new FrameLayout(getContext());
            ImageView v = new ImageView(getContext());
            v.setImageResource(R.drawable.ic_apps);
            int size = Math.round(Ui.iconSize(getContext()) * 0.96f), pad = size / 4;
            v.setPadding(pad, pad, pad, pad);
            v.setBackground(Ui.glass(getContext(), 0x47FFFFFF, size * 0.4f));
            v.setColorFilter(dark ? 0xFF1B1C1F : 0xFFFFFFFF);
            v.setContentDescription(getContext().getString(R.string.section_apps));
            Ui.springy(v);
            v.setOnClickListener(x -> host.openApps());
            cell.addView(v, new FrameLayout.LayoutParams(size, size, Gravity.CENTER));
            row.addView(cell);
        }
        dock.addView(row, new FrameLayout.LayoutParams(-1, -1));
    }

    /** 이 위치의 위젯이 세로로 스크롤되는지 확인한다. */
    boolean widgetScrolls(float x, float y, boolean up) {
        FrameLayout middle = (FrameLayout) pager.getParent();
        float px = x - middle.getLeft(), py = y - middle.getTop();
        for (PageView page : bound) {
            if (page.index != pager.getCurrentItem()) continue;
            for (int i = 0; i < page.getChildCount(); i++) {
                View v = page.getChildAt(i);
                float cx = px - v.getLeft(), cy = py - v.getTop();
                if (v instanceof WidgetFrame && cx >= 0 && cy >= 0 && cx < v.getWidth() && cy < v.getHeight()) {
                    return ((WidgetFrame) v).scrolls(cx, cy, up);
                }
            }
        }
        return false;
    }

    // ---- 끌어서 놓기: 놓일 칸을 표시하고, 이미 있던 앱은 가까운 빈칸으로 비켜난다 ----

    void dragBegin(HomeItem item) {
        dragItem = item;
        dragged = item.app;
        dockBefore = new ArrayList<>(dockApps);
        planned = null;
        pagesBefore = pageCount;
        slot = -1;
        pages.notifyItemInserted(pageCount); // 맨 끝의 + 페이지
        updateDots();
        for (PageView page : bound) {
            page.hideDragged();
            page.invalidate();
        }
        pager.post(pager::requestTransform);
    }

    boolean dragOver(float x, float y, boolean fromDock, boolean fromHome) {
        FrameLayout middle = (FrameLayout) pager.getParent();
        if (y >= dock.getTop() - Ui.dp(getContext(), 6)) {
            scheduleFlip(0);
            highlight(null);
            planned = null;
            combine = null;
            if (dragItem.isWidget() || dragItem.isFolder()) return false;
            List<AppEntry> dockNow = new ArrayList<>(dockBefore);
            dockNow.remove(dragged);
            if (dockNow.size() >= dockMax(getContext())) return false;
            int room = dockNow.size(), count = room + 1 + (Ui.appsButton ? 1 : 0);
            float cell = Math.min(Ui.tablet(getContext()) ? Ui.iconSize(getContext()) + Ui.dp(getContext(), 22) : dock.getWidth() / 4f, dock.getWidth() / (float) count);
            float start = dock.getLeft() + (dock.getWidth() - cell * count) / 2f;
            int at = Math.max(0, Math.min(room, (int) Math.floor((x - start) / cell)));
            dockNow.add(at, dragged);
            planned = new ArrayList<>(items);
            if (fromHome) planned.removeIf(i -> i.key.equals(dragItem.key));
            previewDock(dockNow);
            if (slot != -1000 - at) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            slot = -1000 - at; // 10페이지 이상 격자 코드(100000+)와 겹치지 않게 독 슬롯은 음수 코드를 쓴다
            return true;
        }
        List<AppEntry> dockNow = new ArrayList<>(dockBefore);
        if (fromDock) dockNow.remove(dragged);
        previewDock(dockNow);

        int cw = cellWidth(), ch = cellHeight(), page = pager.getCurrentItem();
        int col = Math.round((x - middle.getLeft() - side) / cw - dragItem.w / 2f);
        int row = Math.round((y - middle.getTop()) / ch - dragItem.h / 2f);
        col = Math.max(0, Math.min(columns - dragItem.w, col));
        row = Math.max(0, Math.min(rows - dragItem.h, row));
        int edge = Ui.dp(getContext(), 20);
        scheduleFlip(x < middle.getLeft() + edge ? -1 : x > middle.getRight() - edge ? 1 : 0);
        HomeItem onto = under(x - middle.getLeft() - side, y - middle.getTop() - Ui.iconSize(getContext()) * 0.25f, cw, ch, page);
        if (onto != null) { // 다른 앱의 한가운데: 폴더로 합친다
            int code = 300000 + page * 10000 + onto.y * 100 + onto.x;
            if (slot != code) {
                slot = code;
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                planned = new ArrayList<>(items);
                planned.removeIf(i -> i.key.equals(dragItem.key));
                combine = onto.key;
                highlight(onto);
            }
            return true;
        }
        combine = null;
        int next = page * 10000 + row * 100 + col;
        if (next != slot) {
            slot = next;
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            HomeItem target = dragItem.copy();
            target.at(page, col, row);
            planned = plan(target);
            highlight(planned != null ? target : null);
        }
        return planned != null;
    }

    private String combine;

    private HomeItem under(float x, float y, int cw, int ch, int page) {
        if (dragItem.isWidget() || dragItem.isFolder()) return null;
        for (HomeItem i : items) {
            if (i.page != page || i.isWidget() || !visible(i) || i.key.equals(dragItem.key)) continue;
            if (groupKeys != null && groupKeys.contains(i.key)) continue; // 함께 끄는 앱 위에서는 합치지 않는다
            float cx = (i.x + 0.5f) * cw, cy = (i.y + 0.5f) * ch - (Ui.homeLabels ? Ui.dp(getContext(), 13) : 0);
            float reach = Ui.iconSize(getContext()) * 0.34f;
            if (Math.abs(x - cx) < reach && Math.abs(y - cy) < reach) return i;
        }
        return null;
    }

    /** 놓으면 합쳐질 앱이나 폴더. 없으면 null. */
    String combineKey() { return combine; }

    HomeItem find(String key) {
        for (HomeItem i : items) if (i.key.equals(key)) return i;
        return null;
    }

    /** 앱이 있던 자리를 새 폴더로 바꾼다. */
    void replace(String key, HomeItem with) {
        HomeItem old = find(key);
        if (old == null) return;
        with.at(old.page, old.x, old.y);
        items.remove(old);
        items.add(with);
        commit();
    }

    /** 폴더를 풀어 안에 있던 앱을 그 자리와 가까운 빈칸에 놓는다. */
    void scatter(String key, List<AppEntry> apps) {
        HomeItem old = find(key);
        if (old == null) return;
        items.remove(old);
        for (AppEntry app : apps) {
            if (has(app.id)) continue;
            HomeItem i = HomeItem.of(app);
            if (!putOn(items, i, old.page, old.x, old.y)) putAnywhere(items, i, old.page);
            items.add(i);
        }
        commit();
    }

    void removeFolders(java.util.function.Predicate<String> gone) {
        if (items.removeIf(i -> i.isFolder() && gone.test(i.folderId()))) commit();
    }

    // ---- 여러 앱을 함께 옮기기 ----

    private java.util.Set<String> groupKeys;

    /** 함께 끄는 앱 목록. 이 앱들은 합치기 대상에서 빠진다. */
    void dragGroup(java.util.Set<String> keys) { groupKeys = keys; }

    /** 함께 끄는 앱들의 칸을 숨기거나 되살린다. */
    void ghostGroup(java.util.Set<String> ids, boolean on) {
        for (PageView page : bound) for (int i = 0; i < page.getChildCount(); i++) {
            View v = page.getChildAt(i);
            HomeItem item = (HomeItem) v.getTag();
            if (item != null && !item.isWidget() && ids.contains(item.key)) v.setAlpha(on ? 0f : 1f);
        }
    }

    /** 함께 옮긴 앱들을 착지한 자리 근처의 빈칸에 차곡차곡 놓는다. 서랍에만 있던 앱도 홈에 새로 놓는다. */
    void placeGroup(HomeItem landing, List<String> ids, java.util.Map<String, AppEntry> byId) {
        for (String id : ids) {
            HomeItem i = find(id);
            if (i == null) {
                AppEntry app = byId.get(id);
                if (app == null) continue;
                i = HomeItem.of(app);
            }
            items.remove(i);
            if (landing == null || !putOn(items, i, landing.page, landing.x, landing.y)) putAnywhere(items, i, landing == null ? 0 : landing.page);
            items.add(i);
        }
        commit();
    }

    private List<HomeItem> plan(HomeItem target) {
        List<HomeItem> out = new ArrayList<>(), pushed = new ArrayList<>();
        for (HomeItem i : items) {
            if (i.key.equals(target.key)) continue;
            if (visible(i) && i.hits(target.page, target.x, target.y, target.w, target.h)) pushed.add(i.copy());
            else out.add(i);
        }
        out.add(target);
        for (HomeItem i : pushed) {
            if (!putOn(out, i, target.page, i.x, i.y)) return null;
            out.add(i);
        }
        return out;
    }

    void dragOut(boolean fromDock, boolean fromHome) {
        scheduleFlip(0);
        highlight(null);
        combine = null;
        slot = -3;
        planned = new ArrayList<>(items);
        if (fromHome) planned.removeIf(i -> i.key.equals(dragItem.key));
        List<AppEntry> dockNow = new ArrayList<>(dockBefore);
        if (fromDock) dockNow.remove(dragged);
        previewDock(dockNow);
    }

    /** 끌고 있는 것이 놓일 자리. */
    HomeItem landing() {
        if (planned != null) for (HomeItem i : planned) if (i.key.equals(dragItem.key)) return i;
        return null;
    }

    void dragEnd(boolean keep) {
        justDropped = dragItem.key;
        groupKeys = null;
        scheduleFlip(0);
        highlight(null);
        if (keep && planned != null) items = planned;
        else dockApps = dockBefore;
        dragItem = null;
        dragged = null;
        planned = null;
        combine = null;
        while (pageCount > pagesBefore && emptyPage(pageCount - 1)) pageCount--; // 끄는 동안 생긴 빈 페이지 정리
        commit();
    }

    private void previewDock(List<AppEntry> now) {
        if (now.equals(dockApps)) return;
        dockApps = now;
        drawDock();
    }

    /** 위젯 크기를 조절하는 동안 격자를 보여준다. */
    void resizing(boolean on) {
        if (resizing == on) return;
        resizing = on;
        for (PageView page : bound) page.invalidate();
    }

    private void highlight(HomeItem target) {
        for (PageView page : bound) page.target(target != null && target.page == page.index ? target : null);
    }

    private void scheduleFlip(int direction) {
        if (direction == dragEdge) return;
        dragEdge = direction;
        removeCallbacks(flip);
        if (direction != 0) postDelayed(flip, 650);
    }

    private void flipPage() {
        int to = pager.getCurrentItem() + dragEdge;
        if (dragEdge == 0 || to < 0) return;
        if (held != null) {
            if (to >= pageCount) return;
            pager.setCurrentItem(to, true);
            postDelayed(flip, 950);
            return;
        }
        if (to >= pageCount) { // 마지막 페이지 너머로 끌면 새 페이지를 만든다
            if (emptyPage(pageCount - 1)) return;
            pageCount++;
            pages.notifyItemChanged(pageCount - 1);
            pages.notifyItemInserted(pageCount);
            updateDots();
        }
        highlight(null);
        planned = null;
        slot = -1;
        pager.setCurrentItem(to, true);
        postDelayed(flip, 1000);
    }

    private final class Pages extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        @Override public int getItemCount() { return pageCount + (editing || dragItem != null ? 1 : 0); }

        @Override public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int type) {
            PageView page = new PageView(parent.getContext());
            page.setLayoutParams(new ViewGroup.LayoutParams(-1, -1));
            return new RecyclerView.ViewHolder(page) { };
        }

        @Override public void onBindViewHolder(RecyclerView.ViewHolder h, int position) {
            PageView page = (PageView) h.itemView;
            page.bind(position);
            bound.add(page);
        }

        @Override public void onViewRecycled(RecyclerView.ViewHolder h) {
            PageView page = (PageView) h.itemView;
            bound.remove(page);
            page.removeAllViews();
        }
    }

    /** 원하는 칸에 앱과 위젯을 놓는 한 페이지. */
    private final class PageView extends ViewGroup {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int index;
        private HomeItem target;

        PageView(Context c) {
            super(c);
            setWillNotDraw(false);
            setClipChildren(false);
        }

        void bind(int position) {
            index = position;
            target = null;
            setScaleX(1f);
            setScaleY(1f);
            setTranslationZ(0);
            setTranslationX(0);
            if (dragItem != null) pager.post(pager::requestTransform);
            removeAllViews();
            setOnClickListener(editing ? v -> tapped() : null);
            setClickable(editing);
            setOnLongClickListener(editing ? v -> lift() : null);
            setLongClickable(editing);
            for (HomeItem item : items) {
                if (item.page != position || !visible(item)) continue;
                View v;
                if (item.isWidget()) {
                    WidgetFrame[] frame = new WidgetFrame[1];
                    frame[0] = new WidgetFrame(getContext(), host.widgetView(item), () -> host.widgetMenu(item, frame[0]));
                    v = frame[0];
                } else {
                    AppCell cell = new AppCell(getContext(), Ui.homeLabels, host);
                    cell.bind(item.app, icons);
                    cell.darkText(dark);
                    v = cell;
                }
                v.setTag(item);
                addView(v);
            }
            if (dragItem != null) hideDragged();
        }

        /** 편집 모드에서 길게 누르면 이 페이지를 들어 옮길 수 있다. */
        private boolean lift() {
            if (index >= pageCount || pageCount < 2) return false;
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            host.pageHeld(this, index);
            return true;
        }

        private float tapX, tapY;

        /** 편집 모드에서는 페이지 전체가 눌리므로, 어디를 탭했는지 직접 찾는다. */
        @Override public boolean onTouchEvent(android.view.MotionEvent e) {
            if (editing && e.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) {
                tapX = e.getX();
                tapY = e.getY();
            }
            return super.onTouchEvent(e);
        }

        /** 빈 곳은 페이지 조작, 앱 위는 여러 개 선택. */
        private void tapped() {
            for (int i = 0; i < getChildCount(); i++) {
                View v = getChildAt(i);
                HomeItem item = (HomeItem) v.getTag();
                if (item == null || item.isWidget() || item.isFolder() || !visible(item)) continue;
                if (tapX >= v.getLeft() && tapX < v.getRight() && tapY >= v.getTop() && tapY < v.getBottom()) {
                    host.selectToggled(item);
                    return;
                }
            }
            host.editTapped();
        }

        void hideDragged() {
            for (int i = 0; i < getChildCount(); i++) {
                View v = getChildAt(i);
                if (((HomeItem) v.getTag()).key.equals(dragItem.key)) v.setAlpha(0f);
            }
        }

        /** 편집 중에는 앱 대신 페이지 전체가 눌린다. */
        @Override public boolean onInterceptTouchEvent(android.view.MotionEvent e) { return editing; }

        void target(HomeItem t) {
            target = t;
            invalidate();
        }

        @Override protected void onMeasure(int ws, int hs) {
            int w = MeasureSpec.getSize(ws), h = MeasureSpec.getSize(hs);
            setMeasuredDimension(w, h);
            for (int i = 0; i < getChildCount(); i++) {
                HomeItem item = (HomeItem) getChildAt(i).getTag();
                getChildAt(i).measure(MeasureSpec.makeMeasureSpec((w - side * 2) / columns * item.w, MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(h / rows * item.h, MeasureSpec.EXACTLY));
            }
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            for (int i = 0; i < getChildCount(); i++) {
                View v = getChildAt(i);
                HomeItem item = (HomeItem) v.getTag();
                int x = side + (r - l - side * 2) / columns * item.x, y = (b - t) / rows * item.y;
                v.layout(x, y, x + v.getMeasuredWidth(), y + v.getMeasuredHeight());
                int[] before = spots.put(item.key, new int[]{index, x, y});
                if (before != null && before[0] == index && (before[1] != x || before[2] != y) && dragItem == null && !item.key.equals(justDropped)) {
                    v.setTranslationX(before[1] - x); // 비켜난 앱이 미끄러지듯 새 자리로 간다
                    v.setTranslationY(before[2] - y);
                    v.animate().translationX(0).translationY(0).setDuration(Ui.BASE).setInterpolator(Ui.EASE).start();
                }
            }
        }

        @Override protected void onDraw(Canvas canvas) {
            if (editing) {
                float gap = Ui.dp(getContext(), 12), corner = Ui.dp(getContext(), 34);
                float inset = Math.max(gap, side - Ui.dp(getContext(), 34));
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0x24FFFFFF);
                canvas.drawRoundRect(inset, 0, getWidth() - inset, getHeight(), corner, corner, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(Ui.dp(getContext(), 1));
                paint.setColor(0x30FFFFFF);
                canvas.drawRoundRect(inset, 0, getWidth() - inset, getHeight(), corner, corner, paint);
                if (index == pageCount) { // 새 페이지 칸
                    float cx = getWidth() / 2f, cy = getHeight() / 2f, s = Ui.dp(getContext(), 22);
                    paint.setStrokeWidth(Ui.dp(getContext(), 4));
                    paint.setStrokeCap(Paint.Cap.ROUND);
                    paint.setColor(0xFFFFFFFF);
                    canvas.drawLine(cx - s, cy, cx + s, cy, paint);
                    canvas.drawLine(cx, cy - s, cx, cy + s, paint);
                }
                paint.setStyle(Paint.Style.FILL);
            }
            boolean dragging = dragItem != null, current = index == pager.getCurrentItem();
            int ink = dark ? 0xFF1B1C1F : 0xFFFFFFFF;
            float cw = (getWidth() - side * 2) / columns, ch = getHeight() / rows;
            if (dragging && !current) { // 옆 페이지는 카드처럼 보인다
                paint.setColor(0x2EFFFFFF);
                float corner = Ui.dp(getContext(), 34);
                canvas.drawRoundRect(0, 0, getWidth(), getHeight(), corner, corner, paint);
                if (index == pageCount) {
                    float cx = index > pager.getCurrentItem() ? Ui.dp(getContext(), 15) : getWidth() - Ui.dp(getContext(), 15);
                    float cy = getHeight() / 2f, s = Ui.dp(getContext(), 7), t = Ui.dp(getContext(), 1);
                    paint.setColor(0xFFFFFFFF);
                    canvas.drawRect(cx - s, cy - t, cx + s, cy + t, paint);
                    canvas.drawRect(cx - t, cy - s, cx + t, cy + s, paint);
                }
            }
            if (current && (dragging || resizing)) drawGrid(canvas, cw, ch, ink);
            if (target == null) return;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Ui.dp(getContext(), 1.6f));
            paint.setColor(ink);
            paint.setAlpha(190);
            float x = side + target.x * cw, y = target.y * ch;
            if (target.isWidget()) {
                float pad = Ui.dp(getContext(), 5), r = Ui.dp(getContext(), 24);
                canvas.drawRoundRect(x + pad, y + pad, x + target.w * cw - pad, y + target.h * ch - pad, r, r, paint);
            } else {
                if (sample == null) sample = new AppCell(getContext(), Ui.homeLabels, host);
                sample.label.setText(target.app == null ? "" : target.app.label);
                sample.measure(MeasureSpec.makeMeasureSpec((int) cw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec((int) ch, MeasureSpec.EXACTLY));
                sample.layout(0, 0, (int) cw, (int) ch);
                View icon = sample.icon;
                float r = icon.getWidth() * 0.4f;
                if (target.key.equals(combine)) { // 폴더가 될 자리는 채워서 보여준다
                    float more = Ui.dp(getContext(), 7);
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(0x73FFFFFF);
                    canvas.drawRoundRect(x + icon.getLeft() - more, y + icon.getTop() - more, x + icon.getRight() + more, y + icon.getBottom() + more, r, r, paint);
                    return;
                }
                canvas.drawRoundRect(x + icon.getLeft(), y + icon.getTop(), x + icon.getRight(), y + icon.getBottom(), r, r, paint);
            }
            paint.setStyle(Paint.Style.FILL);
        }

        private AppCell sample;

        /** 칸과 칸이 만나는 곳마다 작은 점. 위젯 아래에 놓이는 점은 뺀다. */
        private void drawGrid(Canvas canvas, float cw, float ch, int ink) {
            paint.setColor(ink);
            paint.setAlpha(150);
            float half = Ui.dp(getContext(), 1.4f);
            for (int gy = 1; gy < rows; gy++) {
                for (int gx = 1; gx < columns; gx++) {
                    boolean covered = false;
                    for (HomeItem i : items) {
                        covered |= visible(i) && i.page == index && (dragItem == null || !i.key.equals(dragItem.key))
                                && gx > i.x && gx < i.x + i.w && gy > i.y && gy < i.y + i.h;
                    }
                    if (covered) continue;
                    float x = side + gx * cw, y = gy * ch;
                    canvas.drawRect(x - half, y - half, x + half, y + half, paint);
                }
            }
            paint.setAlpha(255);
        }
    }
}
