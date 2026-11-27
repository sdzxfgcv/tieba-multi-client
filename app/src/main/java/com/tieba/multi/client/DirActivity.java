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

/** 贴吧目录：分类 + 二级吧名（点击吧名进入吧信息/帖子） */
public class DirActivity extends Activity {
    private ListView listView;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private MyAdapter adapter;

    private static class Row { String name; boolean category; }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_dir);
        listView = findViewById(R.id.dirList);
        adapter = new MyAdapter(this);
        listView.setAdapter(adapter);
        listView.setOnItemClickListener((p, v, pos, id) -> {
            Row r = adapter.getItem(pos);
            if (r == null || r.category) return;
            Intent i = new Intent(this, ForumActivity.class);
            i.putExtra("kw", r.name);
            startActivity(i);
        });
        load();
    }

    private void load() {
        new Thread(() -> {
            try {
                List<TiebaApi.ForumDir> dirs = TiebaApi.getForumDir();
                List<Row> rows = new ArrayList<>();
                for (TiebaApi.ForumDir d : dirs) {
                    Row cat = new Row(); cat.name = "【" + d.name + "】"; cat.category = true;
                    rows.add(cat);
                    for (String c : d.children) {
                        Row r = new Row(); r.name = c; rows.add(r);
                    }
                }
                final List<Row> result = rows;
                handler.post(() -> { adapter.clear(); adapter.addAll(result); adapter.notifyDataSetChanged(); });
            } catch (Exception e) {
                handler.post(() -> adapter.clear());
            }
        }).start();
    }

    private class MyAdapter extends ArrayAdapter<Row> {
        MyAdapter(Context c) { super(c, 0, new ArrayList<>()); }
        @Override public View getView(int pos, View cv, ViewGroup parent) {
            View v = cv;
            if (v == null) v = LayoutInflater.from(getContext()).inflate(android.R.layout.simple_list_item_1, parent, false);
            Row r = getItem(pos);
            TextView tv = v.findViewById(android.R.id.text1);
            tv.setText(r.name);
            tv.setTextColor(r.category ? 0xFF2B6CB0 : 0xFF333333);
            return v;
        }
    }
}
