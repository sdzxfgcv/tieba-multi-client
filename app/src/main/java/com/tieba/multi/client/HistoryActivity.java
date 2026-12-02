package com.tieba.multi.client;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** 浏览历史：本地保存的看过的帖子 */
public class HistoryActivity extends Activity {
    private ListView listView;
    private MyAdapter adapter;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_history);
        listView = findViewById(R.id.hList);
        adapter = new MyAdapter(this);
        listView.setAdapter(adapter);
        List<HistoryManager.Item> items = HistoryManager.load();
        adapter.addAll(items); adapter.notifyDataSetChanged();
        listView.setOnItemClickListener((p, v, pos, id) -> {
            HistoryManager.Item it = adapter.getItem(pos);
            if (it == null || it.tid.isEmpty()) return;
            Intent i = new Intent(this, DetailActivity.class);
            i.putExtra("tid", it.tid); i.putExtra("title", it.title);
            i.putExtra("summary", it.summary);
            i.putExtra("image", it.imageUrls.isEmpty() ? "" : it.imageUrls.get(0));
            startActivity(i);
        });
    }

    private class MyAdapter extends ArrayAdapter<HistoryManager.Item> {
        MyAdapter(Context c) { super(c, 0, new ArrayList<>()); }
        @Override public View getView(int pos, View cv, ViewGroup parent) {
            View v = cv;
            if (v == null) v = LayoutInflater.from(getContext()).inflate(R.layout.item_thread, parent, false);
            HistoryManager.Item it = getItem(pos);
            ((TextView) v.findViewById(R.id.tTitle)).setText(it.title);
            TextView meta = v.findViewById(R.id.tMeta);
            meta.setClickable(false);
            meta.setTextColor(0xFF888888);
            meta.setText("浏览历史 · tid=" + it.tid);
            ((TextView) v.findViewById(R.id.tSummary)).setText(it.summary);
            android.view.ViewGroup images = v.findViewById(R.id.tImages);
            ImageLoader.bindImages(images, it.imageUrls, null);  // 缓存缩略图，点开看大图
            return v;
        }
    }
}
