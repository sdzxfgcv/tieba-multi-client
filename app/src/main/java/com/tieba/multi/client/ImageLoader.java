package com.tieba.multi.client;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.AsyncTask;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.WeakHashMap;

/** 图片加载器：内存+磁盘缓存（离线可看），后台下载自动显示 */
public final class ImageLoader {
    private static final LruCache<String, Bitmap> CACHE;
    private static final WeakHashMap<ImageView, LoadImageTask> TASKS = new WeakHashMap<>();
    private static File cacheDir;

    static {
        int maxMem = (int) (Runtime.getRuntime().maxMemory() / 1024);
        CACHE = new LruCache<String, Bitmap>(maxMem / 8) {
            @Override protected int sizeOf(String key, Bitmap bmp) {
                return bmp.getByteCount() / 1024;
            }
        };
    }

    private ImageLoader() {}

    public static void init(Context ctx) {
        cacheDir = new File(ctx.getCacheDir(), "tieba_img");
        if (!cacheDir.exists()) cacheDir.mkdirs();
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

    private static String displayUrl(String url) {
        if (url == null) return "";
        if (url.contains("|||")) return url.split("\\|\\|\\|")[0];
        return url;
    }

    /** 缓存 key：去掉 ?tbpicau= 等每次变化的参数，用 URL 主体，保证离线命中 */
    private static String cacheKey(String url) {
        String base = url;
        int q = base.indexOf('?');
        if (q > 0) base = base.substring(0, q);
        return md5(base);
    }

    private static String md5(String s) {
        try {
            byte[] b = MessageDigest.getInstance("MD5").digest(s.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte x : b) sb.append(String.format("%02x", x & 0xff));
            return sb.toString();
        } catch (Exception e) { return Integer.toHexString(s.hashCode()); }
    }

    /** 检测网络是否可用 */
    public static boolean isNetworkAvailable(android.content.Context ctx) {
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager)
                    ctx.getSystemService(android.content.Context.CONNECTIVITY_SERVICE);
            android.net.NetworkInfo ni = cm.getActiveNetworkInfo();
            return ni != null && ni.isConnected();
        } catch (Exception e) { return false; }
    }

    /**
     * 同步取已缓存的图片（先内存、再磁盘），不联网。
     * 用于全屏看图时复用列表已加载过的图片，离线也能看。
     */
    public static Bitmap getCachedBitmap(String rawUrl) {
        String url = displayUrl(rawUrl);
        if (url.isEmpty()) return null;
        Bitmap bmp = CACHE.get(url);
        if (bmp != null) return bmp;
        String ck = cacheKey(url);
        File f = cacheDir != null ? new File(cacheDir, ck + ".jpg") : null;
        if (f != null && f.exists()) {
            try { return BitmapFactory.decodeFile(f.getAbsolutePath()); }
            catch (Exception e) { return null; }
        }
        return null;
    }

    /** 动态绑定多张图片到一个容器（复用：详情页/楼中楼共用） */
    public static void bindImages(final android.view.ViewGroup container,
                                  java.util.List<String> urls,
                                  final android.view.View.OnClickListener onClick) {
        container.removeAllViews();
        if (urls == null) return;
        for (int i = 0; i < urls.size(); i++) {
            final String url = urls.get(i);
            ImageView iv = new ImageView(container.getContext());
            iv.setAdjustViewBounds(true);
            iv.setMaxHeight(320);
            iv.setScaleType(ImageView.ScaleType.FIT_START);
            iv.setPadding(0, 0, 0, 6);
            iv.setVisibility(ImageView.VISIBLE);
            container.addView(iv);
            display(iv, url);
            final int idx = i;
            iv.setOnClickListener(v -> {
                if (onClick != null) onClick.onClick(v);
                else if (url != null && !url.isEmpty()) {
                    // 全屏看图：从本地缓存取已加载的图片，完全离线复用
                    android.content.Intent intent = new android.content.Intent(v.getContext(), ImageViewerActivity.class);
                    intent.putExtra("url", url);
                    intent.putExtra("index", idx + 1);
                    v.getContext().startActivity(intent);
                }
            });
        }
    }

    public static void display(ImageView iv, String rawUrl) {
        String url = displayUrl(rawUrl);
        if (url.isEmpty()) { iv.setVisibility(ImageView.GONE); return; }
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
            String ck = cacheKey(url);
            File f = cacheDir != null ? new File(cacheDir, ck + ".jpg") : null;
            // 1) 先读磁盘缓存（离线可看）
            if (f != null && f.exists()) {
                Bitmap bmp = BitmapFactory.decodeFile(f.getAbsolutePath());
                if (bmp != null) return bmp;
            }
            // 2) 网络下载（单次解码，避免二次读流失败）
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(url).openConnection();
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(15000);
                conn.setRequestProperty("User-Agent", "Mozilla/5.0");
                conn.setRequestProperty("Referer", "https://tieba.baidu.com/");
                if (conn.getResponseCode() != 200) return null;
                InputStream is = conn.getInputStream();
                byte[] bytes = readAll(is);
                is.close();
                if (bytes == null || bytes.length == 0) return null;
                Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                // 保存磁盘缓存
                if (bmp != null && f != null) {
                    try {
                        FileOutputStream os = new FileOutputStream(f);
                        os.write(bytes); os.close();
                    } catch (Exception ignore) {}
                }
                return bmp;
            } catch (Exception e) {
                return null;
            } finally {
                if (conn != null) conn.disconnect();
            }
        }

        private byte[] readAll(InputStream is) throws Exception {
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) != -1) bos.write(buf, 0, n);
            return bos.toByteArray();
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
