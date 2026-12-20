package com.example.galaxyhome;

import android.content.Context;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 앱스 화면. 세로 스크롤 또는 가로 페이지, 무한 스크롤, 하단 검색을 담당한다. */
final class DrawerView extends FrameLayout {
    /** 무한 스크롤은 목록을 이 횟수만큼 이어 붙인 것처럼 보이게 한다. 실제 뷰는 보이는 만큼만 만든다. */
    private static final int LOOPS = 1000;

    interface Host extends FinderView.Host {
        void webSearch(String text);
        List<AppEntry> suggestions(int count);
        void drawerMenu(View anchor);
        void voiceSearch();
    }

    private final Host host;
    private final IconCache icons;
    private int columns, userRows, cellHeight;
    private final RecyclerView list;
    private final GridLayoutManager listLayout;
    private final ViewPager2 pager;
    private final PageDots dots;
    private final TextView empty;
    private final LinearLayout bar, pill;
    private final EditText input;
    private final ImageView clear;
    private final ImageView more, mic, pillMore;
    private final FinderView finder;
    private Prefs prefs;
    private final View line;
    private final ListAdapter listAdapter = new ListAdapter();
    private final PageAdapter pageAdapter = new PageAdapter();

    private List<AppEntry> all = Collections.emptyList();
    private List<AppEntry> shown = Collections.emptyList();
    private final FrameLayout recentCard;
    private List<AppEntry> flat = Collections.emptyList(); // 폴더에 든 앱까지 검색하기 위한 전체 목록
    private List<AppEntry> recent = Collections.emptyList();
    private boolean horizontal, infinite, expanded, searchTop, showRecent;
    private int rows = 5, pageCount = 1, insetTop = -1, insetBottom, insetBars, barInset;
    private boolean keyboardShown, keepResults, releasing;
    private android.os.Parcelable listBefore;

    DrawerView(Context c, IconCache icons, Host host) {
        super(c);
        this.host = host;
        this.icons = icons;
        columns = Ui.columns(c);

        list = new RecyclerView(c) { // 흐려지는 효과를 여백 안쪽이 아니라 화면 끝에 맞춘다
            @Override protected boolean isPaddingOffsetRequired() { return true; }
            @Override protected int getTopPaddingOffset() { return -getPaddingTop(); }
            @Override protected int getBottomPaddingOffset() { return getPaddingBottom(); }
        };
        listLayout = new GridLayoutManager(c, columns);
        list.setLayoutManager(listLayout);
        list.setAdapter(listAdapter);
        list.setItemAnimator(null);
        list.setHasFixedSize(true);
        list.setClipToPadding(false);
        list.setVerticalScrollBarEnabled(false);
        list.setVerticalFadingEdgeEnabled(true);
        list.setFadingEdgeLength(Ui.dp(c, 56));
        list.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrollStateChanged(RecyclerView r, int state) {
                if (state == RecyclerView.SCROLL_STATE_DRAGGING) hideKeyboard();
            }
        });
        addView(list, new LayoutParams(-1, -1));

        pager = new ViewPager2(c);
        pager.setAdapter(pageAdapter);
        SlowPaging.apply(pager);
        addView(pager, new LayoutParams(-1, -1));
        dots = new PageDots(c);
        addView(dots, new LayoutParams(-1, Ui.dp(c, 24), Gravity.BOTTOM));
        pager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override public void onPageScrolled(int position, float offset, int px) {
                dots.position(position % pageCount + offset);
            }
        });

        empty = Ui.text(c, c.getString(R.string.no_results), 15, 0xCCFFFFFF);
        empty.setGravity(Gravity.CENTER);
        addView(empty, new LayoutParams(-1, -1));

        recentCard = new FrameLayout(c);
        addView(recentCard, new LayoutParams(-1, Ui.cellHeight(c) + Ui.dp(c, 4), Gravity.TOP));

        line = new View(c); // 최근 앱과 전체 앱 사이의 구분선
        line.setBackgroundColor(0x59FFFFFF);
        addView(line, new LayoutParams(-1, Math.max(1, Ui.dp(c, 1)), Gravity.TOP));

        more = iconButton(R.drawable.ic_more, R.string.more);
        more.setBackground(Ui.ripple(c, Ui.dp(c, 20)));
        Ui.springy(more);
        more.setOnClickListener(host::drawerMenu);
        addView(more, new LayoutParams(Ui.dp(c, 40), Ui.dp(c, 40), Gravity.TOP | Gravity.END));

        finder = new FinderView(c, icons, host);
        addView(finder, new LayoutParams(-1, -1));

        bar = new LinearLayout(c);
        bar.setGravity(Gravity.CENTER);
        bar.setFocusableInTouchMode(true);
        bar.setPadding(Ui.dp(c, 20), 0, Ui.dp(c, 20), 0);
        pill = new LinearLayout(c);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setBackground(Ui.glass(c, Ui.SEARCH_COLOR, Ui.searchHeight(c) / 2f));
        pill.setPadding(Ui.dp(c, 16), 0, Ui.dp(c, 4), 0);
        ImageView glass = new ImageView(c);
        glass.setImageResource(R.drawable.ic_search);
        pill.addView(glass, new LinearLayout.LayoutParams(Ui.dp(c, 20), Ui.dp(c, 20)));
        input = new EditText(c);
        input.setBackground(null);
        input.setHint(R.string.search);
        input.setHintTextColor(0xE6FFFFFF);
        input.setTextColor(0xFFFFFFFF);
        input.setTextSize(16);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setImeOptions(EditorInfo.IME_ACTION_GO | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        input.setPadding(Ui.dp(c, 8), 0, 0, 0);
        pill.addView(input, new LinearLayout.LayoutParams(0, -1, 1));
        clear = iconButton(R.drawable.ic_close, R.string.clear);
        clear.setVisibility(GONE);
        clear.setOnClickListener(v -> input.setText(""));
        pill.addView(clear, new LinearLayout.LayoutParams(Ui.dp(c, 40), Ui.dp(c, 40)));
        mic = iconButton(R.drawable.ic_mic, R.string.voice);
        mic.setOnClickListener(v -> host.voiceSearch());
        pill.addView(mic, new LinearLayout.LayoutParams(Ui.dp(c, 40), Ui.dp(c, 40)));
        pillMore = iconButton(R.drawable.ic_more, R.string.more);
        pillMore.setVisibility(GONE);
        pillMore.setOnClickListener(host::drawerMenu);
        pill.addView(pillMore, new LinearLayout.LayoutParams(Ui.dp(c, 40), Ui.dp(c, 40)));
        pill.setOnClickListener(v -> openSearch());
        bar.addView(pill, new LinearLayout.LayoutParams(pillWidth(), -1));

        addView(bar, new LayoutParams(-1, Ui.searchHeight(c), Gravity.BOTTOM));

        input.setOnFocusChangeListener((v, focused) -> {
            if (releasing) return;
            input.setCursorVisible(focused);
            if (focused) openSearch();
        });
        if (android.os.Build.VERSION.SDK_INT >= 30) input.setShowSoftInputOnFocus(false); // 키보드는 직접 천천히 올린다
        input.setOnClickListener(v -> openSearch());
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int d) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int d) { }
            @Override public void afterTextChanged(Editable s) {
                clear.setVisibility(s.length() > 0 ? VISIBLE : GONE);
                mic.setVisibility(s.length() > 0 ? GONE : VISIBLE);
                render(false);
                if (s.length() > 0) list.scrollToPosition(0);
                tint();
            }
        });
        input.setOnEditorActionListener((v, action, event) -> {
            if (query().isEmpty()) return true;
            remember();
            if (shown.isEmpty()) host.webSearch(input.getText().toString().trim());
            else host.open(shown.get(0), pill);
            return true;
        });

        addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (b - t != ob - ot) post(this::relayoutPages);
        });
    }

    private ImageView iconButton(int icon, int description) {
        ImageView v = new ImageView(getContext());
        v.setImageResource(icon);
        v.setScaleType(ImageView.ScaleType.CENTER);
        v.setContentDescription(getContext().getString(description));
        return v;
    }

    void insets(int top, int bars, int bottom) {
        boolean keyboard = bottom > bars + Ui.dp(getContext(), 60);
        boolean closed = keyboardShown && !keyboard;
        keyboardShown = keyboard;
        if (top != insetTop || bottom != insetBottom || bars != insetBars) {
            insetTop = top;
            insetBottom = bottom;
            insetBars = bars;
            place();
        }
        if (closed) keyboardClosed();
    }

    /** 뒤로 가기 한 번이면 검색이 끝난다. 결과를 훑어보려고 내린 경우에만 결과를 남겨 둔다. */
    private void keyboardClosed() {
        boolean browsing = keepResults && input.length() > 0;
        keepResults = false;
        if (browsing) releaseInput();
        else closeSearch();
    }

    private void releaseInput() {
        releasing = true;
        input.setCursorVisible(false);
        bar.requestFocus();
        input.clearFocus();
        releasing = false;
    }

    /** 검색창 위치와 최근 앱 표시 여부에 맞춰 각 영역의 자리를 잡는다. */
    private void place() {
        Context c = getContext();
        boolean keepTop = atTop();
        int top = Math.max(0, insetTop), side = Ui.side(c);
        showRecent = !recent.isEmpty() && query().isEmpty() && !expanded;

        barInset = expanded ? insetBottom : insetBars; // 검색 중이 아닐 때 키보드 높이로 앱 칸을 줄이지 않는다
        LayoutParams bp = (LayoutParams) bar.getLayoutParams();
        bp.gravity = searchTop ? Gravity.TOP : Gravity.BOTTOM;
        bp.topMargin = searchTop ? top + Ui.dp(c, 50) : 0;
        bp.bottomMargin = searchTop ? 0 : barInset + Ui.dp(c, 14);

        LayoutParams mp = (LayoutParams) more.getLayoutParams();
        mp.topMargin = top + Ui.dp(c, 6);
        mp.rightMargin = side + Ui.dp(c, 8);
        int contentTop = top + Ui.dp(c, searchTop ? 108 : 50);
        LayoutParams rp = (LayoutParams) recentCard.getLayoutParams();
        rp.topMargin = contentTop;
        rp.leftMargin = rp.rightMargin = side;
        recentCard.setVisibility(showRecent ? VISIBLE : GONE);
        line.setVisibility(showRecent ? VISIBLE : GONE);
        if (showRecent) {
            contentTop += rp.height + Ui.dp(c, 4);
            LayoutParams dp = (LayoutParams) line.getLayoutParams();
            dp.topMargin = contentTop;
            dp.leftMargin = dp.rightMargin = side + Ui.dp(c, 12);
            contentTop += Ui.dp(c, 6);
        }

        LayoutParams fp = (LayoutParams) finder.getLayoutParams();
        int width = getWidth() - getPaddingLeft() - getPaddingRight(), room = width - Ui.dp(c, 900);
        fp.leftMargin = fp.rightMargin = Math.max(side, room / 2); // 넓은 화면에서는 가운데로 모은다
        fp.topMargin = top + Ui.dp(c, searchTop ? 116 : 14);
        fp.bottomMargin = barInset + Ui.dp(c, searchTop ? 8 : 78);

        int below = insetBars + Ui.dp(c, searchTop ? 8 : 68);
        ((LayoutParams) dots.getLayoutParams()).bottomMargin = below;
        LayoutParams pp = (LayoutParams) pager.getLayoutParams();
        pp.topMargin = contentTop;
        pp.bottomMargin = below + Ui.dp(c, 26);
        ((LayoutParams) list.getLayoutParams()).topMargin = contentTop;
        list.setPadding(side, Ui.dp(c, 8), side, barInset + Ui.dp(c, searchTop ? 20 : 84));
        if (keepTop) list.scrollToPosition(0);
        requestLayout();
        post(this::relayoutPages);
    }

    void show(List<AppEntry> apps, List<AppEntry> flat, List<AppEntry> recent, Prefs prefs) {
        this.recent = recent;
        this.flat = flat;
        this.prefs = prefs;
        this.searchTop = prefs.searchTop();
        int wanted = prefs.grid(Prefs.APPS_COLUMNS);
        columns = wanted > 0 ? wanted : Ui.columns(getContext());
        userRows = prefs.grid(Prefs.APPS_ROWS);
        listLayout.setSpanCount(columns);
        recentCard.removeAllViews();
        if (!recent.isEmpty()) {
            CellGrid row = new CellGrid(getContext(), columns, 1);
            for (AppEntry app : recent.subList(0, Math.min(columns, recent.size()))) {
                AppCell cell = new AppCell(getContext(), true, host);
                cell.bind(app, icons);
                row.addView(cell);
            }
            recentCard.addView(row, new LayoutParams(-1, -1));
        }
        boolean horizontal = prefs.direction() == Prefs.HORIZONTAL, infinite = prefs.infinite();
        boolean reset = this.horizontal != horizontal || this.infinite != infinite;
        this.all = apps;
        this.horizontal = horizontal;
        this.infinite = infinite;
        place();
        relayoutPages();
        render(reset);
    }

    private String query() { return AppEntry.normalize(input.getText().toString()); }

    private void render(boolean reset) {
        String q = query();
        if (q.isEmpty()) shown = all;
        else {
            shown = new ArrayList<>();
            for (AppEntry app : flat) if (app.matches(q)) shown.add(app);
        }
        if (showRecent != (q.isEmpty() && !recent.isEmpty() && !expanded)) place();
        boolean landing = expanded && q.isEmpty(), paged = horizontal && q.isEmpty(); // 검색 결과는 항상 세로 목록으로 보여준다
        finder.setVisibility(landing ? VISIBLE : GONE);
        list.setVisibility(paged || landing ? GONE : VISIBLE);
        pager.setVisibility(paged && !landing ? VISIBLE : GONE);
        dots.setVisibility(paged && !expanded ? VISIBLE : GONE);
        empty.setVisibility(shown.isEmpty() && !q.isEmpty() ? VISIBLE : GONE);
        listAdapter.update();
        updatePages(reset);
        if (reset) list.scrollToPosition(0);
    }

    private int listSpace() {
        return getHeight() - ((LayoutParams) list.getLayoutParams()).topMargin - list.getPaddingTop() - list.getPaddingBottom();
    }

    private void relayoutPages() {
        if (getHeight() <= 0) return;
        if (!expanded) { // 키보드가 올라온 동안에는 칸 크기를 바꾸지 않는다
            Context c = getContext();
            LayoutParams pp = (LayoutParams) pager.getLayoutParams();
            int space = getHeight() - pp.topMargin - pp.bottomMargin;
            int fit = userRows > 0 ? userRows : Math.max(2, Math.min(7, space / (Ui.cellHeight(c) - Ui.dp(c, 4))));
            cellHeight = userRows > 0 ? Math.max(Ui.dp(c, 54), listSpace() / userRows) : Ui.cellHeight(c);
            if (fit != rows) {
                rows = fit;
                updatePages(false);
            }
        }
        listAdapter.update(); // 화면 높이에 따라 무한 스크롤 여부가 달라진다
    }

    private void updatePages(boolean reset) {
        int per = rows * columns;
        int seen = pager.getCurrentItem() % Math.max(1, pageCount), before = pageCount;
        pageCount = Math.max(1, (all.size() + per - 1) / per);
        pageAdapter.notifyDataSetChanged();
        dots.count(pageCount);
        if (reset) pager.setCurrentItem(pageAdapter.start(), false);
        else if (pageCount != before) pager.setCurrentItem(pageAdapter.start() + Math.min(seen, pageCount - 1), false); // 앱 수가 바뀌어도 보던 페이지
        dots.position(pager.getCurrentItem() % pageCount);
    }

    // ---- 앱 끌기 ----

    private int dragPush;
    private final Runnable push = this::pushPage;

    /** 이 위치의 칸. 비어 있는 칸도 찾는다. */
    AppCell cellAt(float x, float y) {
        if (finder.getVisibility() == VISIBLE) return null;
        return cellIn(pager.getVisibility() == VISIBLE ? pager : list, x, y, new int[2]);
    }

    /** 함께 끄는 앱들의 칸을 숨기거나 되살린다. */
    void ghostApps(java.util.Set<String> ids, boolean on) {
        ghostIn(pager.getVisibility() == VISIBLE ? pager : list, ids, on);
    }

    private static void ghostIn(ViewGroup parent, java.util.Set<String> ids, boolean on) {
        for (int i = 0; i < parent.getChildCount(); i++) {
            View v = parent.getChildAt(i);
            if (v instanceof AppCell) {
                if (((AppCell) v).app != null && ids.contains(((AppCell) v).app.id)) ((AppCell) v).ghost(on);
            } else if (v instanceof ViewGroup) ghostIn((ViewGroup) v, ids, on);
        }
    }

    static AppCell cellIn(ViewGroup parent, float x, float y, int[] at) {
        for (int i = 0; i < parent.getChildCount(); i++) {
            View v = parent.getChildAt(i);
            if (v instanceof AppCell) {
                v.getLocationInWindow(at);
                if (x >= at[0] && y >= at[1] && x < at[0] + v.getWidth() && y < at[1] + v.getHeight()) return (AppCell) v;
            } else if (v instanceof ViewGroup) {
                AppCell found = cellIn((ViewGroup) v, x, y, at);
                if (found != null) return found;
            }
        }
        return null;
    }

    /** 이 칸이 전체 목록에서 몇 번째 자리인지. 검색 결과처럼 자리가 없으면 -1. */
    int slotOf(AppCell cell) {
        if (!query().isEmpty() || cell == null) return -1;
        if (pager.getVisibility() == VISIBLE) {
            if (!(cell.getParent() instanceof CellGrid)) return -1;
            CellGrid page = (CellGrid) cell.getParent();
            RecyclerView.ViewHolder h = ((RecyclerView) pager.getChildAt(0)).findContainingViewHolder(page);
            if (h == null || h.getBindingAdapterPosition() < 0) return -1;
            return h.getBindingAdapterPosition() % pageCount * page.getChildCount() + page.indexOfChild(cell);
        }
        int at = list.getChildAdapterPosition(cell);
        return at < 0 ? -1 : listAdapter.cycle == 0 ? at : at % listAdapter.cycle;
    }

    /** 끄는 동안 가장자리에 머물면 페이지를 넘기거나 목록을 민다. */
    void dragNear(float x, float y) {
        int edge = Ui.dp(getContext(), 26), way = 0;
        if (pager.getVisibility() == VISIBLE) way = x < edge ? -1 : x > getWidth() - edge ? 1 : 0;
        else if (list.getVisibility() == VISIBLE) {
            int top = ((LayoutParams) list.getLayoutParams()).topMargin;
            way = y > getHeight() * 0.86f ? 1 : y < top + edge ? -1 : 0;
        }
        if (way == dragPush) return;
        dragPush = way;
        removeCallbacks(push);
        if (way != 0) postDelayed(push, pager.getVisibility() == VISIBLE ? 600 : 120);
    }

    private void pushPage() {
        if (dragPush == 0) return;
        if (pager.getVisibility() == VISIBLE) {
            int to = pager.getCurrentItem() + dragPush;
            if (to >= 0 && to < pageAdapter.getItemCount()) pager.setCurrentItem(to, true);
            postDelayed(push, 1000);
        } else {
            list.scrollBy(0, dragPush * Ui.dp(getContext(), 7));
            postDelayed(push, 16);
        }
    }

    void dragDone() {
        dragPush = 0;
        removeCallbacks(push);
    }

    /** 닫기 동작과 겹치지 않도록, 목록이 맨 위에 있을 때만 아래로 끌어 닫을 수 있다. */
    boolean atTop() {
        if (finder.getVisibility() == VISIBLE) return !finder.canScrollVertically(-1);
        if (pager.getVisibility() == VISIBLE || shown.isEmpty()) return true;
        View first = listLayout.findViewByPosition(0);
        return first != null && first.getTop() >= list.getPaddingTop();
    }

    void openSearch() {
        expand(true);
        input.requestFocus();
        input.setCursorVisible(true);
        input.post(() -> {
            if (expanded) SlowKeyboard.show(input); // 그사이 검색을 닫았으면 올리지 않는다
        });
    }

    boolean searching() { return expanded; }

    void closeSearch() {
        SlowKeyboard.hide(input);
        releaseInput();
        keepResults = false;
        if (input.length() > 0) input.setText("");
        expand(false);
    }

    /** 닫을 때는 검색만 정리하고, 보던 페이지와 스크롤 위치는 그대로 둔다. */
    void reset() {
        closeSearch();
        list.stopScroll();
    }

    /** 정렬을 바꿨을 때처럼 처음부터 보여줘야 할 때. */
    void toStart() {
        closeSearch();
        list.stopScroll();
        list.scrollToPosition(0);
        pager.setCurrentItem(pageAdapter.start(), false);
    }

    void hideKeyboard() {
        if (keyboardShown) keepResults = true;
        SlowKeyboard.hide(input);
    }

    private int pillWidth() { return Ui.searchWidth(getContext()); }

    private void fillFinder() {
        if (prefs != null) finder.show(host.suggestions(columns), columns, prefs.ids("recent_searches"));
    }

    void refreshFinder() { if (expanded) fillFinder(); }

    /** 검색해서 앱을 열었을 때 검색어를 남긴다. */
    void remember() {
        String text = input.getText().toString().trim().replace('\n', ' ');
        if (!expanded || text.isEmpty() || prefs == null) return;
        List<String> all = prefs.ids("recent_searches");
        all.remove(text);
        all.add(0, text);
        prefs.ids("recent_searches", new ArrayList<>(all.subList(0, Math.min(10, all.size()))));
    }

    private static final int[] GLOW = {0xF25C5674, 0xF2566A8C, 0xF24F6E64}, HINT = {0xFFB9A2FF, 0xFF86B4FF, 0xFF7FD6C2};
    private final android.graphics.drawable.GradientDrawable pillShape = new android.graphics.drawable.GradientDrawable();
    private android.animation.ValueAnimator glowAnimator;
    private float glow;

    /** 0은 평소 모습, 1은 검색 중 모습. 색, 안내 문구, 버튼이 함께 이어지며 변한다. */
    private void glow(float g) {
        glow = g;
        android.animation.ArgbEvaluator mix = new android.animation.ArgbEvaluator();
        int[] now = new int[3];
        for (int i = 0; i < 3; i++) now[i] = (int) mix.evaluate(g, Ui.SEARCH_COLOR, GLOW[i]);
        pillShape.setOrientation(android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT);
        pillShape.setColors(now);
        pillShape.setCornerRadius(Ui.searchHeight(getContext()) / 2f);
        pillShape.setStroke(Math.max(1, Ui.dp(getContext(), 0.7f)), 0x40FFFFFF);
        if (pill.getBackground() != pillShape) pill.setBackground(pillShape);
        pillMore.setAlpha(g);
        more.setAlpha(1 - g);
        more.setVisibility(g >= 1 ? INVISIBLE : VISIBLE);
        pillMore.setVisibility(g <= 0 ? GONE : VISIBLE);
        // 안내 문구는 잠깐 옅어졌다가 새 문구로 떠오른다
        float fade = Math.abs(g - 0.35f) < 0.35f ? Math.abs(g - 0.35f) / 0.35f : 1f;
        if (g <= 0) fade = 1f;
        input.setHint(g > 0.35f ? R.string.search_hint : R.string.search);
        input.setHintTextColor(((int) (0xE6 * Math.min(1f, fade)) << 24) | 0xFFFFFF);
        tint();
    }

    private void glowTo(boolean on) {
        if (glowAnimator != null) glowAnimator.cancel();
        glowAnimator = android.animation.ValueAnimator.ofFloat(glow, on ? 1f : 0f);
        glowAnimator.setDuration(on ? SlowKeyboard.PILL_MS : Ui.BASE);
        glowAnimator.setInterpolator(Ui.EASE);
        glowAnimator.addUpdateListener(a -> glow((float) a.getAnimatedValue()));
        glowAnimator.start();
    }

    /** 안내 문구에만 그라데이션을 입힌다. 입력한 글자는 흰색이다. */
    private void tint() {
        android.graphics.Shader shader = null;
        if (glow > 0.35f && input.length() == 0) {
            android.animation.ArgbEvaluator mix = new android.animation.ArgbEvaluator();
            int[] now = new int[3];
            for (int i = 0; i < 3; i++) now[i] = (int) mix.evaluate(Math.min(1f, (glow - 0.35f) / 0.5f), 0xFFFFFFFF, HINT[i]);
            shader = new android.graphics.LinearGradient(0, 0, Ui.dp(getContext(), 170), 0, now, null, android.graphics.Shader.TileMode.CLAMP);
        }
        input.getPaint().setShader(shader);
        input.invalidate();
    }

    /** 키보드가 움직이는 동안 검색창이 바로 위에 붙어 따라간다. */
    void followKeyboard(int bottom) {
        bar.setTranslationY(searchTop || bottom < 0 ? 0 : barInset - bottom);
    }

    void searchFor(String text) {
        expand(true);
        input.setText(text);
        input.setSelection(input.length());
    }

    private void expand(boolean open) {
        if (expanded == open) return;
        if (open) listBefore = listLayout.onSaveInstanceState();
        expanded = open;
        if (open) fillFinder();
        place();
        render(false);
        if (open && query().isEmpty()) finder.appear();
        if (!open && listBefore != null) { // 세로 목록도 검색 전 위치로
            android.os.Parcelable back = listBefore;
            listBefore = null;
            listLayout.onRestoreInstanceState(back);
        }
        glowTo(open);
        Ui.animateWidth(pill, open ? Ui.searchWide(getContext()) : pillWidth(), open ? SlowKeyboard.PILL_MS : Ui.BASE);
    }

    private final class ListAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        private int cycle, count;

        void update() {
            int size = shown.size();
            cycle = (size + columns - 1) / columns * columns; // 마지막 줄을 채워 다음 바퀴도 첫 칸에서 시작
            int visible = listSpace();
            boolean overflow = getHeight() > 0 && cycle / columns * cellHeight() > visible;
            boolean loop = infinite && query().isEmpty() && overflow;
            count = loop ? cycle * LOOPS : size;
            notifyDataSetChanged();
        }

        private int cellHeight() { return cellHeight > 0 ? cellHeight : Ui.cellHeight(getContext()); }

        @Override public int getItemCount() { return count; }

        @Override public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int type) {
            AppCell cell = new AppCell(getContext(), true, host);
            cell.setLayoutParams(new RecyclerView.LayoutParams(-1, cellHeight()));
            return new RecyclerView.ViewHolder(cell) { };
        }

        @Override public void onBindViewHolder(RecyclerView.ViewHolder h, int position) {
            if (h.itemView.getLayoutParams().height != cellHeight()) {
                h.itemView.getLayoutParams().height = cellHeight();
                h.itemView.requestLayout();
            }
            int i = cycle == 0 ? 0 : position % cycle;
            ((AppCell) h.itemView).bind(i < shown.size() ? shown.get(i) : null, icons);
        }
    }

    private final class PageAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        private boolean loop() { return infinite && pageCount > 1; }

        int start() { return loop() ? pageCount * (LOOPS / 2) : 0; }

        @Override public int getItemCount() { return loop() ? pageCount * LOOPS : pageCount; }

        @Override public int getItemViewType(int position) { return rows * 100 + columns; }

        @Override public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int type) {
            int pageRows = type / 100, columns = type % 100;
            CellGrid grid = new CellGrid(getContext(), columns, pageRows);
            int side = Ui.side(getContext());
            grid.setPadding(side, 0, side, 0);
            grid.setLayoutParams(new ViewGroup.LayoutParams(-1, -1));
            for (int i = 0; i < columns * pageRows; i++) grid.addView(new AppCell(getContext(), true, host));
            return new RecyclerView.ViewHolder(grid) { };
        }

        @Override public void onBindViewHolder(RecyclerView.ViewHolder h, int position) {
            CellGrid grid = (CellGrid) h.itemView;
            int from = position % pageCount * grid.getChildCount();
            for (int i = 0; i < grid.getChildCount(); i++) {
                int index = from + i;
                ((AppCell) grid.getChildAt(i)).bind(index < all.size() ? all.get(index) : null, icons);
            }
        }
    }
}
