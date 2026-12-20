package com.example.galaxyhome;

import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

/** 열린 폴더. 이름과 색을 바로 바꿀 수 있고, 바깥을 누르면 닫힌다. */
final class FolderView extends FrameLayout {
    private int INK; // 바탕색에 맞춰 고른 글자색
    private boolean bright, dimmed, raised, typing;
    private float restY = -1; // 이름을 고치느라 올라가기 전의 자리
    private final int cell, columns, userRows;
    private final FolderStore.Folder folder;
    private final EditText name;
    private final LinearLayout colors;
    private final List<android.widget.ImageView> heads = new java.util.ArrayList<>();

    private final LinearLayout panel;
    private final List<AppEntry> items;
    private final RecyclerView grid;

    void refresh(List<AppEntry> apps) {
        items.clear();
        items.addAll(apps);
        grid.getAdapter().notifyDataSetChanged();
        int height = gridHeight();
        if (grid.getLayoutParams().height == height) return;
        grid.getLayoutParams().height = height;
        grid.requestLayout();
        panel.post(() -> { // 커진 만큼 화면 밖으로 나가지 않게
            float at = raised && restY >= 0 ? restY : panel.getY();
            restY = within(at);
            if (!raised) panel.animate().y(restY).setDuration(Ui.FAST).setInterpolator(Ui.EASE).start();
        });
    }

    private int gridHeight() {
        int rows = Math.max(1, (items.size() + columns - 1) / columns);
        int room = getResources().getDisplayMetrics().heightPixels - Ui.dp(getContext(), 260);
        return Math.max(cell, Math.min(Math.min(rows, userRows > 0 ? userRows : 4) * cell, room));
    }

    private float within(float y) {
        int margin = Ui.dp(getContext(), 16);
        return Math.max(margin * 3, Math.min(getHeight() - panel.getHeight() - margin * 2, y));
    }

    /** 키보드가 내려가면 이름 입력을 끝내고 창도 원래 자리로 돌아간다. */
    void keyboard(boolean open) {
        if (open) typing = true;
        else if (typing) {
            typing = false;
            panel.requestFocus();
            raise(false);
        }
    }

    private void raise(boolean up) {
        if (raised == up) return;
        raised = up;
        if (up && restY < 0 && panel.getHeight() > 0) restY = panel.getY();
        float to = up ? Ui.dp(getContext(), 56) : restY >= 0 ? restY : panel.getTop();
        panel.animate().y(to).setDuration(Ui.BASE).setInterpolator(Ui.EASE).start();
    }

    /** 고른 색, 또는 배경화면에 맞춘 색을 창과 글자에 입힌다. */
    private void paint() {
        Context c = getContext();
        int[] tone = Ui.folderTone(dimmed, folder.color), glassColors = new int[3];
        // 뒤를 흐리게 할 수 있으면 더 투명하게 (기존보다 20% 더 투명: 불투명도 × 0.8)
        int alpha = android.os.Build.VERSION.SDK_INT >= 31 ? 0x93000000 : 0xBE000000;
        for (int k = 0; k < 3; k++) glassColors[k] = tone[k] & 0xFFFFFF | alpha;
        bright = android.graphics.Color.luminance(tone[0]) > 0.36f;
        INK = bright ? 0xFF1B1D22 : 0xFFFFFFFF;
        android.graphics.drawable.GradientDrawable glass = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR, glassColors);
        glass.setCornerRadius(Ui.dp(c, 30));
        glass.setStroke(Math.max(1, Ui.dp(c, 1)), bright ? 0x80FFFFFF : 0x38FFFFFF);
        panel.setBackground(glass);
        name.setTextColor(INK);
        name.setHintTextColor(INK & 0xFFFFFF | 0x80000000);
        for (android.widget.ImageView v : heads) v.setColorFilter(INK);
        for (int i = 0; i < colors.getChildCount(); i++) {
            boolean on = FolderStore.COLORS[i] == folder.color;
            ((android.graphics.drawable.GradientDrawable) colors.getChildAt(i).getBackground())
                    .setStroke(Ui.dp(c, on ? 2.5f : 1), on ? INK : INK & 0xFFFFFF | 0x50000000);
        }
        if (grid.getAdapter() != null) grid.getAdapter().notifyDataSetChanged();
    }

    /** 끌고 있는 손가락이 아직 폴더 창 안에 있는지. */
    boolean holds(float x, float y) {
        int more = Ui.dp(getContext(), 14);
        return x > panel.getX() - more && y > panel.getY() - more
                && x < panel.getX() + panel.getWidth() + more && y < panel.getY() + panel.getHeight() + more;
    }

    AppCell cellAt(float x, float y) { return DrawerView.cellIn(grid, x, y, new int[2]); }

    /** 폴더 아이콘이 있던 자리 근처에 펼쳐지고, 닫을 때 그리로 돌아간다. */
    void openFrom(android.graphics.Rect from) {
        panel.post(() -> {
            if (from == null) return;
            int margin = Ui.dp(getContext(), 16);
            float x = Math.max(margin, Math.min(getWidth() - panel.getWidth() - margin, from.centerX() - panel.getWidth() / 2f));
            float y = Math.max(margin * 3, Math.min(getHeight() - panel.getHeight() - margin * 2, from.centerY() - panel.getHeight() / 2f));
            panel.setX(x);
            restY = y;
            if (!raised) panel.setY(y);
            panel.setPivotX(from.centerX() - x);
            panel.setPivotY(from.centerY() - y);
        });
    }

    void close(Runnable end) {
        panel.animate().cancel();
        panel.animate().scaleX(0.3f).scaleY(0.3f).setDuration(Ui.FAST).setInterpolator(Ui.EASE).start();
        animate().cancel();
        animate().alpha(0f).setDuration(Ui.FAST).setInterpolator(Ui.EASE).withEndAction(end).start();
    }

    interface Host extends AppCell.Actions {
        void closeFolder();
        void folderEdited();
        void addApps(FolderStore.Folder folder);
    }

    private android.widget.ImageView headButton(int icon, int text, Runnable action) {
        android.widget.ImageView v = new android.widget.ImageView(getContext());
        v.setImageResource(icon);
        int pad = Ui.dp(getContext(), 9);
        v.setPadding(pad, pad, pad, pad);
        heads.add(v);
        v.setContentDescription(getContext().getString(text));
        v.setBackground(Ui.ripple(getContext(), Ui.dp(getContext(), 22)));
        v.setOnClickListener(x -> action.run());
        return Ui.springy(v);
    }

    FolderView(Context c, FolderStore.Folder folder, List<AppEntry> apps, IconCache icons, Host host, boolean rename, int userColumns, int userRows, boolean dimmed) {
        super(c);
        this.folder = folder;
        this.dimmed = dimmed;
        this.userRows = userRows;
        items = new java.util.ArrayList<>(apps);
        setBackgroundColor(0x1F000000);
        setOnClickListener(v -> host.closeFolder());
        columns = userColumns > 0 ? userColumns : (Ui.tablet(c) ? 5 : 4);
        cell = Ui.cellHeight(c);

        panel = new LinearLayout(c);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setClickable(true);
        int pad = Ui.dp(c, 18);
        panel.setPadding(pad, pad, pad, pad);
        panel.setFocusableInTouchMode(true); // 이름 입력이 끝나면 포커스를 받아 둔다

        name = new EditText(c);
        name.setText(folder.name);
        name.setHint(R.string.folder_name);
        name.setTextSize(21);
        name.setTypeface(Ui.medium());
        name.setBackground(null);
        name.setGravity(Gravity.CENTER_VERTICAL);
        name.setPadding(Ui.dp(c, 10), 0, 0, 0);
        name.setOnFocusChangeListener((v, on) -> { // 키보드에 가리지 않게 위로 올린다
            raise(on);
            InputMethodManager keys = c.getSystemService(InputMethodManager.class);
            if (!on && keys != null && v.getWindowToken() != null) keys.hideSoftInputFromWindow(v.getWindowToken(), 0);
        });
        name.setOnClickListener(v -> raise(true));
        name.setSingleLine(true);
        name.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        name.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int d) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int d) { }
            @Override public void afterTextChanged(Editable s) {
                folder.name = s.toString().trim();
                host.folderEdited();
            }
        });
        LinearLayout head = new LinearLayout(c);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(name, new LinearLayout.LayoutParams(0, Ui.dp(c, 48), 1));
        colors = new LinearLayout(c);
        colors.setVisibility(GONE);
        head.addView(headButton(R.drawable.ic_palette, R.string.folder_color, () ->
                colors.setVisibility(colors.getVisibility() == VISIBLE ? GONE : VISIBLE)), new LinearLayout.LayoutParams(Ui.dp(c, 44), Ui.dp(c, 44)));
        head.addView(headButton(R.drawable.ic_add_circle, R.string.add_apps, () -> host.addApps(folder)),
                new LinearLayout.LayoutParams(Ui.dp(c, 44), Ui.dp(c, 44)));
        panel.addView(head);

        colors.setGravity(Gravity.CENTER);
        for (int color : FolderStore.COLORS) {
            View dot = new View(c);
            android.graphics.drawable.GradientDrawable d = Ui.round(color, Ui.dp(c, 12));
            dot.setBackground(d);
            dot.setOnClickListener(v -> {
                folder.color = color;
                host.folderEdited();
                paint();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(c, 24), Ui.dp(c, 24));
            lp.leftMargin = lp.rightMargin = Ui.dp(c, 6);
            colors.addView(dot, lp);
        }
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, Ui.dp(c, 32));
        cp.bottomMargin = Ui.dp(c, 10);
        panel.addView(colors, cp);

        grid = new RecyclerView(c);
        grid.setLayoutManager(new GridLayoutManager(c, columns));
        grid.setAdapter(new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            @Override public int getItemCount() { return items.size(); }
            @Override public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup p, int type) {
                AppCell v = new AppCell(c, true, host);
                v.setLayoutParams(new RecyclerView.LayoutParams(-1, cell));
                return new RecyclerView.ViewHolder(v) { };
            }
            @Override public void onBindViewHolder(RecyclerView.ViewHolder h, int i) {
                AppCell v = (AppCell) h.itemView;
                v.bind(items.get(i), icons);
                v.darkText(bright);
            }
        });
        panel.addView(grid, new LinearLayout.LayoutParams(-1, gridHeight()));
        paint();

        int width = Math.min(c.getResources().getDisplayMetrics().widthPixels - Ui.dp(c, 32), columns * Ui.dp(c, 104) + pad * 2);
        addView(panel, new LayoutParams(width, -2, Gravity.CENTER));
        panel.setScaleX(0.3f);
        panel.setScaleY(0.3f);
        setAlpha(0f);
        animate().alpha(1f).setDuration(Ui.FAST).setInterpolator(Ui.EASE).start();
        panel.animate().scaleX(1f).scaleY(1f).setDuration(Ui.BASE).setInterpolator(Ui.EASE).start();
        if (rename) name.post(() -> {
            name.requestFocus();
            name.selectAll();
            InputMethodManager imm = c.getSystemService(InputMethodManager.class);
            if (imm != null) imm.showSoftInput(name, InputMethodManager.SHOW_IMPLICIT);
        });
    }
}
