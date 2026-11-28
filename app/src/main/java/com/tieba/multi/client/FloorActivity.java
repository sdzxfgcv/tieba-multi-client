package com.tieba.multi.client;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 楼中楼：显示回复列表，图片自动加载（复用 item_post / ImageLoader） */
public class FloorActivity extends Activity {
    private ListView listView;
    private TextView title;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private MyAdapter adapter;
    private String tid, pid;
    private static final SimpleDateFormat DF = new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA);

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_floor);
        tid = getIntent().getStringExtra("tid");
        pid = getIntent().getStringExtra("pid");
        title = findViewById(R.id.flTitle);
        listView = findViewById(R.id.flList);
        title.setText("楼中楼 · 加载中");
        adapter = new MyAdapter(this);
        listView.setAdapter(adapter);
        listView.setOnItemClickListener((p, v, pos, id) -> {
            TiebaApi.PostItem it = adapter.getItem(pos);
            if (it == null || it.imageUrls.isEmpty()) return;
            Intent i = new Intent(this, WebActivity.class);
            i.putExtra("url", ImageLoader.getBigUrl(it.imageUrls.get(0)));
            i.putExtra("title", "查看大图");
            startActivity(i);
        });
        load();
    }

    private void load() {
        new Thread(() -> {
            try {
                List<TiebaApi.PostItem> r = TiebaApi.getFloor(tid, pid, 1);
                handler.post(() -> {
                    adapter.clear(); adapter.addAll(r); adapter.notifyDataSetChanged();
                    title.setText("楼中楼 · " + r.size() + " 条回复");
                });
            } catch (Exception e) {
                handler.post(() -> title.setText("加载失败：" + e.getMessage()));
            }
        }).start();
    }

    private class MyAdapter extends ArrayAdapter<TiebaApi.PostItem> {
        MyAdapter(Context c) { super(c, 0, new ArrayList<>()); }
        @Override public View getView(int pos, View cv, ViewGroup parent) {
            View v = cv;
            if (v == null) v = LayoutInflater.from(getContext()).inflate(R.layout.item_post, parent, false);
            TiebaApi.PostItem it = getItem(pos);
            ((TextView) v.findViewById(R.id.pFloor)).setText("#" + it.floor);
            ((TextView) v.findViewById(R.id.pMeta)).setText(it.author + "  " + formatTime(it.time));
            ((TextView) v.findViewById(R.id.pContent)).setText(it.content);
            ImageView img = v.findViewById(R.id.pImage);
            if (it.imageUrls.isEmpty() || TextUtils.isEmpty(it.imageUrls.get(0))) {
                img.setVisibility(View.GONE);
            } else {
                ImageLoader.display(img, it.imageUrls.get(0));
            }
            return v;
        }
    }

    private static String formatTime(String ts) {
        try {
            long t = Long.parseLong(ts);
            if (t > 10000000000L) t /= 1000;
            return DF.format(new Date(t * 1000));
        } catch (Exception e) { return ""; }
    }
}
