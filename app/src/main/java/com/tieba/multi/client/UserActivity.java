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

/** 用户主页：完整资料 + 最新动态 */
public class UserActivity extends Activity {
    private ListView listView;
    private TextView title;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private MyAdapter adapter;
    private String uid;

    private static class Row { String title, meta, summary; }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_user);
        uid = getIntent().getStringExtra("uid");
        title = findViewById(R.id.uTitle);
        listView = findViewById(R.id.uList);
        title.setText("用户主页 uid=" + uid);
        adapter = new MyAdapter(this);
        listView.setAdapter(adapter);
        load();
    }

    private void load() {
        new Thread(() -> {
            try {
                TiebaApi.UserProfile u = TiebaApi.getUserProfile(uid);
                List<Row> rows = new ArrayList<>();
                Row r1 = new Row();
                r1.title = (u.showName.isEmpty() ? u.name : u.showName);
                r1.meta = u.gender + (u.ip.isEmpty() ? "" : " · IP " + u.ip)
                        + (u.level.isEmpty() ? "" : " · Lv" + u.level);
                r1.summary = "发帖 " + u.postNum + " · 获赞 " + u.agreeNum
                        + " · 粉丝 " + u.fans + " · 关注 " + u.follows
                        + (u.age.isEmpty() ? "" : " · " + u.age + "岁")
                        + "\n会员 " + u.vipLevel + " 级 · 成长值 " + u.levelScore
                        + (u.formerName.isEmpty() ? "" : "\n曾用名：" + u.formerName)
                        + (u.intro.isEmpty() ? "" : "\n简介：" + u.intro);
                rows.add(r1);
                if (!u.latestTitle.isEmpty() || !u.latestContent.isEmpty()) {
                    Row r2 = new Row();
                    r2.title = "最新动态：" + u.latestTitle;
                    r2.summary = u.latestContent
                            + (u.latestImages.isEmpty() ? "" : "\n[图片 " + u.latestImages.size() + " 张]");
                    rows.add(r2);
                }
                final List<Row> result = rows;
                handler.post(() -> {
                    adapter.clear(); adapter.addAll(result); adapter.notifyDataSetChanged();
                    title.setText("用户主页 · " + (u.showName.isEmpty() ? u.name : u.showName));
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
            TextView meta = v.findViewById(R.id.tMeta);
            meta.setOnClickListener(null);
            meta.setClickable(false);
            meta.setText(r.meta);
            ((TextView) v.findViewById(R.id.tSummary)).setText(r.summary);
            return v;
        }
    }
}
