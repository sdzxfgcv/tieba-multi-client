package com.tieba.multi.client;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.AsyncTask;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.WeakHashMap;

/** 简易图片加载器：后台下载 + 内存缓存复用，自动显示，无需点击 */
public final class ImageLoader {
    private static final LruCache<String, Bitmap> CACHE;
    private static final WeakHashMap<ImageView, LoadImageTask> TASKS = new WeakHashMap<>();

    static {
        int maxMem = (int) (Runtime.getRuntime().maxMemory() / 1024);
        CACHE = new LruCache<String, Bitmap>(maxMem / 8) {
            @Override protected int sizeOf(String key, Bitmap bmp) {
                return bmp.getByteCount() / 1024;
            }
        };
    }

    /** 取大图 URL（点开看原图时用） */
    public static String getBigUrl(String url) {
        if (url == null) return "";
        if (url.contains("|||")) {
            String[] parts = url.split("\\|\\|\\|");
            return parts.length > 1 ? parts[1] : parts[0];
        }
        return url;
    }

    private ImageLoader() {}

    public static void display(ImageView iv, String url) {
        if (url == null || url.isEmpty()) { iv.setVisibility(ImageView.GONE); return; }
        // URL 可能带 ||| 分隔的 [显示图|||大图]
        if (url.contains("|||")) url = url.split("\\|\\|\\|")[0];
        Bitmap cached = CACHE.get(url);
        if (cached != null) { iv.setImageBitmap(cached); iv.setVisibility(ImageView.VISIBLE); return; }
        LoadImageTask old = TASKS.get(iv);
        if (old != null) old.cancel(true);
        iv.setVisibility(ImageView.VISIBLE);
        iv.setImageBitmap(null);
        LoadImageTask task = new LoadImageTask(iv);
        TASKS.put(iv, task);
        task.execute(url);
    }

    private static class LoadImageTask extends AsyncTask<String, Void, Bitmap> {
        private final ImageView iv;
        private String url;
        LoadImageTask(ImageView iv) { this.iv = iv; }

        @Override protected Bitmap doInBackground(String... urls) {
            url = urls[0];
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(urls[0]).openConnection();
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(15000);
                conn.setRequestProperty("User-Agent", "Mozilla/5.0");
                conn.setRequestProperty("Referer", "https://tieba.baidu.com/");
                if (conn.getResponseCode() != 200) return null;
                InputStream is = conn.getInputStream();
                // 先读尺寸，按屏幕宽度压缩加载，防止大图/OOM
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inJustDecodeBounds = true;
                BitmapFactory.decodeStream(is, null, opts);
                is.close();

                int reqW = iv.getWidth() > 0 ? iv.getWidth() : 720;
                int scale = 1;
                if (opts.outWidth > reqW) scale = Math.max(1, opts.outWidth / reqW);
                if (scale > 4) scale = 4; // 最多缩 4 倍

                is = conn.getInputStream();
                BitmapFactory.Options real = new BitmapFactory.Options();
                real.inSampleSize = scale;
                Bitmap bmp = BitmapFactory.decodeStream(is, null, real);
                is.close();
                return bmp;
            } catch (Exception e) {
                return null;
            } finally {
                if (conn != null) conn.disconnect();
            }
        }

        @Override protected void onPostExecute(Bitmap bmp) {
            if (bmp != null && url != null) {
                CACHE.put(url, bmp);
                iv.setImageBitmap(bmp);
                iv.setVisibility(ImageView.VISIBLE);
            } else {
                iv.setVisibility(ImageView.GONE);
            }
        }
    }
}
