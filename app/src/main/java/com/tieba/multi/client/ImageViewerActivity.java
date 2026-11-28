package com.tieba.multi.client;

import android.app.Activity;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

/** 全屏看图：只从本地缓存取图（复用列表已加载的图片），完全离线 */
public class ImageViewerActivity extends Activity {
    private ImageView imageView;
    private String url;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_image_viewer);
        imageView = findViewById(R.id.ivImage);
        TextView hint = findViewById(R.id.ivHint);
        url = getIntent().getStringExtra("url");
        int idx = getIntent().getIntExtra("index", 1);

        // 从缓存取图（内存→磁盘），不联网
        Bitmap bmp = ImageLoader.getCachedBitmap(url);
        if (bmp != null) {
            imageView.setImageBitmap(bmp);
            hint.setText("第 " + idx + " 张 · 已缓存（离线可看）");
        } else {
            hint.setText("该图片未缓存，请回到列表加载后再点开");
            Toast.makeText(this, "图片未缓存，需先联网加载列表", Toast.LENGTH_SHORT).show();
        }

        // 点击关闭
        imageView.setOnClickListener(v -> finish());
    }
}
