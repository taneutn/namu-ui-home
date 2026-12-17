package com.example.galaxyhome;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.util.Log;
import android.util.LruCache;
import android.widget.ImageView;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 모든 아이콘을 같은 둥근 사각형으로 다듬어, 필요할 때 백그라운드에서 그린다. */
final class IconCache {
    private final Context context;
    private final int size;
    private final Path shape;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newFixedThreadPool(3);
    private final LruCache<String, Bitmap> cache =
            new LruCache<String, Bitmap>((int) (Runtime.getRuntime().maxMemory() / 1024 / 5)) {
                @Override protected int sizeOf(String key, Bitmap value) { return value.getByteCount() / 1024; }
            };

    IconCache(Context c) {
        context = c;
        size = Ui.dp(c, 88); // 가장 큰 앱 크기에서도 선명하게
        shape = squircle(size);
    }

    void evict(String packageName) {
        for (String key : cache.snapshot().keySet()) if (key.startsWith(packageName + "/") || key.startsWith("folder:")) cache.remove(key);
    }

    void into(ImageView view, AppEntry app) {
        Bitmap hit = cache.get(app.id);
        view.setTag(app.id);
        view.setImageBitmap(hit);
        if (hit != null) return;
        worker.execute(() -> {
            if (!app.id.equals(view.getTag())) return; // 이미 화면에서 지나간 칸
            Bitmap ready = cache.get(app.id);
            Bitmap icon = ready != null ? ready : render(app);
            cache.put(app.id, icon);
            main.post(() -> {
                if (!app.id.equals(view.getTag())) return;
                view.setImageBitmap(icon);
                view.setAlpha(0f);
                view.animate().alpha(1f).setDuration(120).start();
            });
        });
    }

    /** 폴더 아이콘: 바탕 위에 안에 든 앱을 작게 늘어놓는다. */
    private Bitmap renderFolder(AppEntry folder) {
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        paint.setColor(folder.folderColor);
        canvas.drawPath(shape, paint);
        paint.setColor(Color.WHITE);
        int count = folder.members.size(), across = count <= 9 ? 3 : 4;
        float pad = size * 0.14f, step = (size - pad * 2) / across, mini = step * 0.84f;
        for (int i = 0; i < Math.min(count, across * across); i++) {
            AppEntry app = folder.members.get(i);
            Bitmap icon = cache.get(app.id);
            if (icon == null) {
                icon = render(app);
                cache.put(app.id, icon);
            }
            float x = pad + step * (i % across) + (step - mini) / 2, y = pad + step * (i / across) + (step - mini) / 2;
            canvas.drawBitmap(icon, null, new android.graphics.RectF(x, y, x + mini, y + mini), paint);
        }
        return out;
    }

    private Bitmap render(AppEntry app) {
        if (app.isFolder()) return renderFolder(app);
        Drawable source;
        try {
            source = app.info.getIcon(0);
        } catch (RuntimeException | OutOfMemoryError e) { // 손상된 아이콘 때문에 런처가 죽지 않게 한다
            Log.w("GalaxyHome", "Icon failed: " + app.id, e);
            source = null;
        }
        if (!(source instanceof AdaptiveIconDrawable)) { // 제조사가 미리 다듬은 그림이면 앱에 든 원본을 찾아본다
            Drawable original = original(app);
            if (original instanceof AdaptiveIconDrawable || source == null) source = original;
        }
        if (source == null) source = context.getPackageManager().getDefaultActivityIcon();

        Bitmap full = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(full);
        if (source instanceof AdaptiveIconDrawable) {
            AdaptiveIconDrawable icon = (AdaptiveIconDrawable) source;
            int bleed = Math.round(size * AdaptiveIconDrawable.getExtraInsetFraction());
            draw(icon.getBackground(), canvas, -bleed, size + bleed);
            draw(icon.getForeground(), canvas, -bleed, size + bleed);
        } else {
            fill(source, canvas);
        }

        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        paint.setShader(new BitmapShader(full, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        new Canvas(out).drawPath(shape, paint);
        full.recycle();

        if (Process.myUserHandle().equals(app.user)) return out;
        Drawable badged = context.getPackageManager()
                .getUserBadgedIcon(new BitmapDrawable(context.getResources(), out), app.user);
        Bitmap withBadge = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        draw(badged, new Canvas(withBadge), 0, size);
        return withBadge;
    }

    private Drawable original(AppEntry app) {
        try {
            android.content.pm.ApplicationInfo info = app.info.getApplicationInfo();
            int id = android.os.Build.VERSION.SDK_INT >= 31 ? app.info.getActivityInfo().getIconResource() : info.icon;
            if (id == 0) return null;
            return context.getPackageManager().getResourcesForApplication(info)
                    .getDrawableForDensity(id, android.util.DisplayMetrics.DENSITY_XXXHIGH, null);
        } catch (android.content.pm.PackageManager.NameNotFoundException | RuntimeException | OutOfMemoryError e) {
            return null;
        }
    }

    /**
     * 예전 방식의 아이콘을 칸에 꽉 채운다. 투명한 여백은 잘라내고, 네모나 동그라미 아이콘은 가장자리 색을
     * 바탕에 깔아 테두리가 보이지 않게 한다. 모양이 제각각인 로고만 흰 바탕 위에 크게 놓는다.
     */
    private void fill(Drawable source, Canvas canvas) {
        Bitmap raw = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        draw(source, new Canvas(raw), 0, size);
        int[] px = new int[size * size];
        raw.getPixels(px, 0, size, 0, 0, size, size);
        int left = size, top = size, right = -1, bottom = -1, solid = 0;
        for (int i = 0; i < px.length; i++) {
            if (px[i] >>> 24 < 160) continue; // 그림자는 세지 않는다
            int x = i % size, y = i / size;
            left = Math.min(left, x);
            right = Math.max(right, x);
            top = Math.min(top, y);
            bottom = Math.max(bottom, y);
            solid++;
        }
        if (right < left) {
            canvas.drawColor(Color.WHITE);
            canvas.drawBitmap(raw, 0, 0, null);
            raw.recycle();
            return;
        }
        int w = right - left + 1, h = bottom - top + 1;
        float ratio = Math.min(w, h) / (float) Math.max(w, h);
        boolean plate = ratio > 0.9f && solid > w * h * 0.74f; // 네모는 1, 동그라미는 약 0.785
        canvas.drawColor(plate ? edgeColor(px, left, top, right, bottom) : Color.WHITE);
        float scale = plate ? size * 1.03f / Math.min(w, h) : size * 0.8f / Math.max(w, h);
        android.graphics.Matrix m = new android.graphics.Matrix();
        m.setTranslate(-(left + w / 2f), -(top + h / 2f));
        m.postScale(scale, scale);
        m.postTranslate(size / 2f, size / 2f);
        canvas.drawBitmap(raw, m, new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG));
        raw.recycle();
    }

    /** 네 변 가운데 부근의 색을 평균 낸다. */
    private int edgeColor(int[] px, int left, int top, int right, int bottom) {
        long r = 0, g = 0, b = 0;
        int n = 0, in = Math.max(2, (right - left) / 25), cx = (left + right) / 2, cy = (top + bottom) / 2, span = (right - left) / 8;
        for (int d = -span; d <= span; d++) {
            int[] spots = {(top + in) * size + cx + d, (bottom - in) * size + cx + d, (cy + d) * size + left + in, (cy + d) * size + right - in};
            for (int at : spots) {
                if (at < 0 || at >= px.length || px[at] >>> 24 < 200) continue;
                r += Color.red(px[at]);
                g += Color.green(px[at]);
                b += Color.blue(px[at]);
                n++;
            }
        }
        return n == 0 ? Color.WHITE : Color.rgb((int) (r / n), (int) (g / n), (int) (b / n));
    }

    private static void draw(Drawable d, Canvas c, int from, int to) {
        if (d == null) return;
        d.setBounds(from, from, to, to);
        d.draw(c);
    }

    /** 모서리가 부드럽게 이어지는 초타원. */
    private static Path squircle(int size) {
        Path p = new Path();
        double r = size / 2.0, n = 3.9;
        for (int i = 0; i < 180; i++) {
            double t = Math.PI * 2 * i / 180, cos = Math.cos(t), sin = Math.sin(t);
            float x = (float) (r + r * Math.signum(cos) * Math.pow(Math.abs(cos), 2 / n));
            float y = (float) (r + r * Math.signum(sin) * Math.pow(Math.abs(sin), 2 / n));
            if (i == 0) p.moveTo(x, y); else p.lineTo(x, y);
        }
        p.close();
        return p;
    }
}
