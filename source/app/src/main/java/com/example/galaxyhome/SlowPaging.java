package com.example.galaxyhome;

import android.util.DisplayMetrics;
import android.view.View;

import androidx.recyclerview.widget.LinearSmoothScroller;
import androidx.recyclerview.widget.PagerSnapHelper;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

/** 페이지를 넘긴 뒤 기본보다 천천히, 부드럽게 멈추게 한다. */
final class SlowPaging extends PagerSnapHelper {
    private static final int SETTLE_MS = 560;
    private RecyclerView list;

    static void apply(ViewPager2 pager) {
        pager.setOffscreenPageLimit(1); // 옆 페이지를 미리 그려 넘길 때 끊기지 않게 한다
        View child = pager.getChildAt(0);
        if (!(child instanceof RecyclerView)) return;
        RecyclerView list = (RecyclerView) child;
        list.setOnFlingListener(null);
        SlowPaging snap = new SlowPaging();
        snap.list = list;
        snap.attachToRecyclerView(list);
    }

    @Override protected RecyclerView.SmoothScroller createScroller(RecyclerView.LayoutManager manager) {
        if (!(manager instanceof RecyclerView.SmoothScroller.ScrollVectorProvider)) return null;
        return new LinearSmoothScroller(list.getContext()) {
            @Override protected void onTargetFound(View target, RecyclerView.State state, Action action) {
                int[] d = calculateDistanceToFinalSnap(manager, target);
                if (d != null && (d[0] != 0 || d[1] != 0)) action.update(d[0], d[1], SETTLE_MS, Ui.EASE);
            }

            @Override protected float calculateSpeedPerPixel(DisplayMetrics m) { return 180f / m.densityDpi; }
        };
    }
}
