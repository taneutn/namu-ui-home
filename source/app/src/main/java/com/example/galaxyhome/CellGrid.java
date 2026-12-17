package com.example.galaxyhome;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

/** 모든 칸의 크기가 같은 격자. 앱이 적은 페이지에서도 칸이 늘어나지 않는다. */
final class CellGrid extends ViewGroup {
    private final int columns;
    private final int rows;
    private boolean centered;

    CellGrid(Context c, int columns, int rows) {
        super(c);
        this.columns = columns;
        this.rows = rows;
    }

    /** 독처럼 한 줄을 가운데로 모은다. 태블릿에서 아이콘이 양 끝으로 벌어지지 않게 한다. */
    static CellGrid centeredRow(Context c, int count) {
        CellGrid g = new CellGrid(c, Math.max(1, count), 1);
        g.centered = true;
        return g;
    }

    private int cellWidth(int width) {
        int inner = width - getPaddingLeft() - getPaddingRight();
        if (!centered) return inner / columns;
        return Math.min(Ui.tablet(getContext()) ? Ui.iconSize(getContext()) + Ui.dp(getContext(), 22) : inner / 4, inner / columns);
    }

    @Override protected void onMeasure(int ws, int hs) {
        int w = MeasureSpec.getSize(ws), h = MeasureSpec.getSize(hs);
        int cw = MeasureSpec.makeMeasureSpec(cellWidth(w), MeasureSpec.EXACTLY);
        int ch = MeasureSpec.makeMeasureSpec((h - getPaddingTop() - getPaddingBottom()) / rows, MeasureSpec.EXACTLY);
        for (int i = 0; i < getChildCount(); i++) getChildAt(i).measure(cw, ch);
        setMeasuredDimension(w, h);
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int start = centered ? (r - l - columns * cellWidth(r - l)) / 2 : getPaddingLeft();
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            int x = start + (i % columns) * v.getMeasuredWidth();
            int y = getPaddingTop() + (i / columns) * v.getMeasuredHeight();
            v.layout(x, y, x + v.getMeasuredWidth(), y + v.getMeasuredHeight());
        }
    }
}
