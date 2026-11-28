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
import android.widget.AbsListView;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 话题帖子列表：点击热榜话题后进入，显示该话题下的帖子（原生 API，非网页） */
public class TopicActivity extends Activity {
    private ListView listView;
    private TextView title;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private MyAdapter adapter;
    private String topicId, topicName;
    private int page = 1;
    private boolean loading = false;
    private static final SimpleDateFormat DF = new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA);

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_topic);
        topicId = getIntent().getStringExtra("topicId");
        topicName = getIntent().getStringExtra("topicName");
        title = findViewById(R.id.tTitle);
        listView = findViewById(R.id.tList);
        title.setText(topicName == null ? "话题帖子" : topicName);
        adapter = new MyAdapter(this);
        listView.setAdapter(adapter);
        listView.setOnScrollListener(new AbsListView.OnScrollListener() {
            @Override public void onScrollStateChanged(AbsListView v, int s) {}
            @Override public void onScroll(AbsListView v, int first, int visible, int total) {
                if (!loading && total > 0 && first + visible >= total - 2 && adapter.getCount() > 0) {
                    page++; load();
                }
            }
        });
        listView.setOnItemClickListener((p, v, pos, id) -> {
            TiebaApi.ThreadItem it = adapter.getItem(pos);
            if (it == null || TextUtils.isEmpty(it.tid)) return;
            Intent i = new Intent(this, DetailActivity.class);
            i.putExtra("tid", it.tid); i.putExtra("title", it.title);
            startActivity(i);
        });
        load();
    }

    private void load() {
        if (loading) return;
        loading = true;
        title.setText(topicName + " · 加载中");
        new Thread(() -> {
            try {
                List<TiebaApi.ThreadItem> r = TiebaApi.getTopicThreads(topicId, page);
                handler.post(() -> {
                    if (page == 1) adapter.clear();
                    adapter.addAll(r); adapter.notifyDataSetChanged();
                    title.setText(topicName + " · " + adapter.getCount() + " 帖");
                    loading = false;
                });
            } catch (Exception e) {
                final int p = page;
                handler.post(() -> { title.setText("加载失败：" + e.getMessage()); if (p > 1) page--; loading = false; });
            }
        }).start();
    }

    private class MyAdapter extends ArrayAdapter<TiebaApi.ThreadItem> {
        MyAdapter(Context c) { super(c, 0, new ArrayList<>()); }
        @Override public View getView(int pos, View cv, ViewGroup parent) {
            View v = cv;
            if (v == null) v = LayoutInflater.from(getContext()).inflate(R.layout.item_thread, parent, false);
            TiebaApi.ThreadItem it = getItem(pos);
            ((TextView) v.findViewById(R.id.tTitle)).setText(it.title);
            TextView meta = v.findViewById(R.id.tMeta);
            meta.setText("吧:" + it.forum + " · " + it.author + " · " + it.replyNum + "回复");
            meta.setOnClickListener(null);
            meta.setClickable(false);
            meta.setTextColor(0xFF888888);
            ((TextView) v.findViewById(R.id.tSummary)).setText(it.summary);
            return v;
        }
    }
}
