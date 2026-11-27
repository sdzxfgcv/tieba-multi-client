package com.tieba.multi.client;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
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

/** 吧信息页：吧名/成员数/帖子数/简介/精品分类(可点)/吧务 */
public class ForumActivity extends Activity {
    private TextView title;
    private ListView listView;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private MyAdapter adapter;
    private String kw;
    private TiebaApi.ForumInfo info;

    private static class Row {
        String title, meta, summary;
        String cid; // 非空表示可点击进分类
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_forum);
        kw = getIntent().getStringExtra("kw");
        title = findViewById(R.id.fTitle);
        listView = findViewById(R.id.fList);
        title.setText("加载吧信息：" + kw);
        adapter = new MyAdapter(this);
        listView.setAdapter(adapter);
        findViewById(R.id.fThreads).setOnClickListener(v -> openThreads("0"));
        listView.setOnItemClickListener((p, v, pos, id) -> {
            Row r = adapter.getItem(pos);
            if (r != null && r.cid != null) openThreads(r.cid);
        });
        load();
    }

    private void openThreads(String cid) {
        Intent i = new Intent(this, MainActivity.class);
        i.putExtra("kw", kw);
        i.putExtra("cid", cid);
        i.putExtra("title", kw + (cid.equals("0") ? "" : " · 分类"));
        startActivity(i);
    }

    private void load() {
        new Thread(() -> {
            try {
                info = TiebaApi.getForumInfo(kw);
                List<Row> rows = new ArrayList<>();
                Row r1 = new Row();
                r1.title = info.name;
                r1.meta = "fid=" + info.id + " · " + info.firstClass + " / " + info.secondClass;
                r1.summary = info.slogan;
                rows.add(r1);
                Row r2 = new Row();
                r2.title = "成员 " + info.memberNum + " · 主题 " + info.threadNum + " · 帖子 " + info.postNum;
                r2.meta = "分类：" + info.firstClass + " / " + info.secondClass;
                r2.summary = info.slogan;
                rows.add(r2);
                if (!info.managers.isEmpty()) {
                    Row mr = new Row();
                    mr.title = "吧务团队";
                    mr.summary = info.managers;
                    rows.add(mr);
                }
                // 分类（可点）
                for (int i = 0; i < info.classNames.size(); i++) {
                    Row c = new Row();
                    c.title = info.classNames.get(i);
                    c.meta = "点击看该分类帖子";
                    c.cid = info.classIds.get(i);
                    rows.add(c);
                }
                final List<Row> result = rows;
                handler.post(() -> {
                    adapter.clear(); adapter.addAll(result); adapter.notifyDataSetChanged();
                    title.setText("吧信息 · " + info.name);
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
            if (v == null) v = LayoutInflater.from(getContext()).inflate(R.layout.item_forum, parent, false);
            Row r = getItem(pos);
            ((TextView) v.findViewById(R.id.tTitle)).setText(r.title);
            TextView meta = v.findViewById(R.id.tMeta);
            meta.setOnClickListener(null);
            meta.setClickable(false);
            meta.setText(r.meta);
            ((TextView) v.findViewById(R.id.tSummary)).setText(r.summary);
            return v;
        }
    }
}
