package com.gathin.tvhome;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.hardware.display.DisplayManager;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.LruCache;
import android.view.Display;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;

import java.io.File;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class TscoWallpaper {
    private final Activity activity;
    private final FrameLayout root;
    private final ImageView image;
    private final View widgets;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final LruCache<String, Bitmap> blurCache = new LruCache<>(6);
    private final SharedPreferences state;
    private final DisplayManager displays;
    private final Paint glassPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Matrix glassMatrix = new Matrix();
    private final RectF widgetBounds = new RectF();
    private final int[] rootPosition = new int[2];
    private final int[] surfacePosition = new int[2];
    private Bitmap blurred;
    private BitmapShader glassShader;
    private boolean stopped;
    private int generation;
    private long lastWake = -5_000;
    private boolean displayOn;
    private final DisplayManager.DisplayListener displayListener = new DisplayManager.DisplayListener() {
        @Override public void onDisplayAdded(int id) { }
        @Override public void onDisplayRemoved(int id) { }

        @Override public void onDisplayChanged(int id) {
            if (id != Display.DEFAULT_DISPLAY) return;
            Display display = displays.getDisplay(id);
            boolean on = display != null && display.getState() == Display.STATE_ON;
            if (on && !displayOn) wake();
            displayOn = on;
        }
    };

    TscoWallpaper(Activity activity, FrameLayout root) {
        this.activity = activity;
        this.root = root;
        widgets = root.findViewById(R.id.iranWidgets);
        state = activity.getSharedPreferences("tsco_wallpaper", Context.MODE_PRIVATE);
        image = new ImageView(activity);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        image.setImageResource(R.drawable.tsco_default_wallpaper);
        root.addView(image, 0, new FrameLayout.LayoutParams(-1, -1));
        displays = activity.getSystemService(DisplayManager.class);
        if (displays != null) {
            Display display = displays.getDisplay(Display.DEFAULT_DISPLAY);
            displayOn = display != null && display.getState() == Display.STATE_ON;
            displays.registerDisplayListener(displayListener, new Handler(Looper.getMainLooper()));
        }
    }

    void wake() {
        long now = SystemClock.elapsedRealtime();
        if (now - lastWake < 2_000) return;
        lastWake = now;
        choose();
    }

    @SuppressWarnings("deprecation")
    void choose() {
        if (stopped) return;
        int request = ++generation;
        worker.execute(() -> {
            File folder = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    "LauncherWallpapers");
            File[] files = folder.listFiles(file -> file.isFile()
                    && file.getName().toLowerCase(Locale.ROOT).matches(".*\\.(jpg|jpeg|png|webp)"));
            List<File> candidates = files == null ? new ArrayList<>() : Arrays.asList(files);
            Collections.shuffle(candidates);
            String previous = state.getString("previous", "");
            candidates.sort(java.util.Comparator.comparing(file -> file.getPath().equals(previous)));
            Bitmap picture = null;
            String key = "default";
            String path = "";
            for (File candidate : candidates) {
                picture = decode(candidate);
                if (picture == null) continue;
                path = candidate.getPath();
                key = path + ":" + candidate.lastModified() + ":" + candidate.length();
                break;
            }
            Bitmap blur = blurCache.get(key);
            if (blur == null) {
                blur = blur(picture);
                blurCache.put(key, blur);
            }
            Bitmap selected = picture;
            Bitmap frosted = blur;
            String selectedPath = path;
            activity.runOnUiThread(() -> {
                if (stopped || request != generation) return;
                if (selected == null) image.setImageResource(R.drawable.tsco_default_wallpaper);
                else image.setImageBitmap(selected);
                blurred = frosted;
                glassShader = new BitmapShader(frosted, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                widgets.setBackground(new FrostedGlass());
                View grid = root.findViewById(R.id.grid);
                grid.invalidate();
                state.edit().putString("previous", selectedPath).apply();
            });
        });
    }

    void close() {
        stopped = true;
        if (displays != null) displays.unregisterDisplayListener(displayListener);
        worker.shutdownNow();
    }

    private Bitmap decode(File file) {
        try {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getPath(), options);
            if (options.outWidth <= 0 || options.outHeight <= 0) return null;
            int sample = 1;
            while ((long) (options.outWidth / sample) * (options.outHeight / sample) > 3840L * 2160L
                    || Math.max(options.outWidth, options.outHeight) / sample > 4096) sample *= 2;
            options.inJustDecodeBounds = false;
            options.inSampleSize = sample;
            options.inPreferredConfig = Bitmap.Config.RGB_565;
            return WallpaperOrientation.apply(BitmapFactory.decodeFile(file.getPath(), options),
                    WallpaperOrientation.degrees(file));
        } catch (RuntimeException | OutOfMemoryError unreadable) {
            return null;
        }
    }

    private Bitmap blur(Bitmap source) {
        int width = source == null ? 192 : Math.max(1, Math.round(192f * source.getWidth()
                / Math.max(source.getWidth(), source.getHeight())));
        int height = source == null ? 108 : Math.max(1, Math.round(192f * source.getHeight()
                / Math.max(source.getWidth(), source.getHeight())));
        Bitmap result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(result);
        if (source == null) {
            Drawable fallback = activity.getDrawable(R.drawable.tsco_default_wallpaper);
            fallback.setBounds(0, 0, width, height);
            fallback.draw(canvas);
        } else {
            canvas.drawBitmap(source, null, new RectF(0, 0, width, height), new Paint(Paint.FILTER_BITMAP_FLAG));
        }
        int[] pixels = new int[width * height];
        int[] work = new int[pixels.length];
        result.getPixels(pixels, 0, width, 0, 0, width, height);
        for (int pass = 0; pass < 3; pass++) {
            boxBlur(pixels, work, width, height, 1, width);
            boxBlur(work, pixels, height, width, width, 1);
        }
        result.setPixels(pixels, 0, width, 0, 0, width, height);
        return result;
    }

    private static void boxBlur(int[] source, int[] result, int length, int lines, int step, int lineStep) {
        final int radius = 4;
        for (int line = 0; line < lines; line++) {
            int base = line * lineStep;
            for (int index = 0; index < length; index++) {
                int red = 0, green = 0, blue = 0;
                for (int delta = -radius; delta <= radius; delta++) {
                    int pixel = source[base + Math.min(length - 1, Math.max(0, index + delta)) * step];
                    red += (pixel >> 16) & 255;
                    green += (pixel >> 8) & 255;
                    blue += pixel & 255;
                }
                result[base + index * step] = 0xff000000 | ((red / 9) << 16) | ((green / 9) << 8) | (blue / 9);
            }
        }
    }

    void drawGlass(Canvas canvas, View surface, RectF rect, float corner, int opacity) {
        if (glassShader == null) return;
        root.getLocationInWindow(rootPosition);
        surface.getLocationInWindow(surfacePosition);
        float scale = Math.max((float) root.getWidth() / blurred.getWidth(),
                (float) root.getHeight() / blurred.getHeight());
        glassMatrix.setScale(scale, scale);
        glassMatrix.postTranslate((root.getWidth() - blurred.getWidth() * scale) / 2 + rootPosition[0] - surfacePosition[0],
                (root.getHeight() - blurred.getHeight() * scale) / 2 + rootPosition[1] - surfacePosition[1]);
        glassShader.setLocalMatrix(glassMatrix);
        glassPaint.setShader(glassShader);
        glassPaint.setAlpha(opacity);
        canvas.drawRoundRect(rect, corner, corner, glassPaint);
        glassPaint.setShader(null);
    }

    private final class FrostedGlass extends Drawable {

        @Override public void draw(Canvas canvas) {
            float corner = 20 * widgets.getResources().getDisplayMetrics().density;
            widgetBounds.set(getBounds());
            drawGlass(canvas, widgets, widgetBounds, corner, 215);
            glassPaint.setColor(0x9e142338);
            canvas.drawRoundRect(widgetBounds, corner, corner, glassPaint);
        }

        @Override public void setAlpha(int alpha) { }
        @Override public void setColorFilter(ColorFilter filter) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
