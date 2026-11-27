package com.tieba.multi.client;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** 吧信息页：吧名/成员数/帖子数/简介/精品分类/吧务 */
public class ForumActivity extends Activity {
    private TextView title;
    private ListView listView;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private MyAdapter adapter;
    private String kw;

    private static class Row { String title, meta, summary; }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_forum);
        kw = getIntent().getStringExtra("kw");
        title = findViewById(R.id.fTitle);
        listView = findViewById(R.id.fList);
        title.setText("加载吧信息：" + kw);
        adapter = new MyAdapter(this);
        listView.setAdapter(adapter);
        findViewById(R.id.fThreads).setOnClickListener(v -> {
            android.content.Intent i = new android.content.Intent(this, MainActivity.class);
            i.putExtra("kw", kw);
            startActivity(i);
        });
        load();
    }

    private void load() {
        new Thread(() -> {
            try {
                TiebaApi.ForumInfo f = TiebaApi.getForumInfo(kw);
                List<Row> rows = new ArrayList<>();
                Row r1 = new Row();
                r1.title = f.name;
                r1.meta = "fid=" + f.id + " · " + f.firstClass + " / " + f.secondClass;
                r1.summary = f.slogan;
                rows.add(r1);
                Row r2 = new Row();
                r2.title = "成员 " + f.memberNum + " · 主题 " + f.threadNum + " · 帖子 " + f.postNum;
                r2.summary = "吧务：" + f.managers;
                rows.add(r2);
                if (f.goodClasses != null && !f.goodClasses.isEmpty()) {
                    Row r3 = new Row();
                    r3.title = "精品分类";
                    r3.summary = f.goodClasses;
                    rows.add(r3);
                }
                final List<Row> result = rows;
                handler.post(() -> {
                    adapter.clear(); adapter.addAll(result); adapter.notifyDataSetChanged();
                    title.setText("吧信息 · " + f.name);
                });
            } catch (Exception e) {
                handler.post(() -> title.setText("加载失败：" + e.getMessage()));
            }
        }).start();
    }

    private class MyAdapter extends ArrayAdapter<Row> {
        MyAdapter(Context c) { super(c, 0, new ArrayList<>()); }
        @Override public View getView(int pos, View cv, ViewGroup parent) {
            View v = cv;
            if (v == null) v = LayoutInflater.from(getContext()).inflate(R.layout.item_thread, parent, false);
            Row r = getItem(pos);
            ((TextView) v.findViewById(R.id.tTitle)).setText(r.title);
            ((TextView) v.findViewById(R.id.tMeta)).setText(r.meta);
            ((TextView) v.findViewById(R.id.tSummary)).setText(r.summary);
            return v;
        }
    }
}
