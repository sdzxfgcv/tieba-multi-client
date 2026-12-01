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
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class MoreActivity extends Activity {
    private ListView listView;
    private TextView status;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private ItemAdapter adapter;
    private int feedOffset = 0;
    private int feedPage = 1;  // App 原生推荐接口页码
    private boolean feedMode = false;
    private boolean feedLoading = false;
    // 首页推荐去重：服务端 offset 是随机池，不同页会重复，记录已加载的 tid
    private final java.util.HashSet<String> feedSeenTids = new java.util.HashSet<>();
    private int feedEmptyTries = 0;

    private static class Row {
        String title, meta, summary, tid, url, kw, topicId, topicName;
        java.util.List<String> imageUrls = new java.util.ArrayList<>();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_more);
        listView = findViewById(R.id.mList);
        status = findViewById(R.id.mStatus);
        adapter = new ItemAdapter(this);
        listView.setAdapter(adapter);
        listView.setOnScrollListener(new android.widget.AbsListView.OnScrollListener() {
            @Override public void onScrollStateChanged(android.widget.AbsListView v, int s) {}
            @Override public void onScroll(android.widget.AbsListView v, int first, int visible, int total) {
                if (feedMode && !feedLoading && total > 0 && first + visible >= total - 2) {
                    feedEmptyTries = 0;
                    loadFeed(true);  // offset 推进交给 loadFeed 内部去重循环
                }
            }
        });

        findViewById(R.id.mTopic).setOnClickListener(v -> { feedMode = false; run("热榜话题", () -> {
            List<TiebaApi.TopicItem> r = TiebaApi.getTopicList();
            List<Row> rows = new ArrayList<>();
            for (TiebaApi.TopicItem t : r) {
                Row x = new Row();
                x.title = t.name;
                x.meta = "讨论 " + t.discussNum + " · 话题 #" + t.id;
                x.summary = t.desc;
                x.topicId = t.id;
                x.topicName = t.name;
                rows.add(x);
            }
            return rows;
        }); });
        findViewById(R.id.mFeed).setOnClickListener(v -> {
            feedMode = true; feedOffset = 0; feedPage = 1; feedEmptyTries = 0;
            feedSeenTids.clear();  // 换一批：允许之前看过的再次出现
            loadFeed(false);
        });
        findViewById(R.id.mForumRec).setOnClickListener(v -> { feedMode = false; run("推荐吧", () -> {
            JSONObject j = TiebaApi.getForumRecommend();
            List<Row> rows = new ArrayList<>();
            // 真正的推荐吧列表在 recommend_forum_info
            JSONArray rec = j.optJSONArray("recommend_forum_info");
            if (rec != null) {
                for (int i = 0; i < rec.length(); i++) {
                    JSONObject f = rec.optJSONObject(i);
                    Row x = new Row();
                    x.title = f.optString("forum_name", "");
                    x.meta = "成员 " + f.optString("member_count", "")
                            + " · 帖子 " + f.optString("thread_count", "");
                    x.summary = f.optString("slogan", "") + " · " + f.optString("recom_reason", "");
                    x.kw = x.title; // 点击进吧
                    rows.add(x);
                }
            }
            // 热门搜索词
            JSONObject hs = j.optJSONObject("hot_search");
            if (hs != null && !hs.optString("search_title", "").isEmpty()) {
                Row x = new Row();
                x.title = hs.optString("search_title", "");
                x.summary = "热门搜索";
                rows.add(x);
            }
            if (rows.isEmpty()) {
                Row x = new Row(); x.title = "暂无推荐吧数据"; rows.add(x);
            }
            return rows;
        }); });
        listView.setOnItemClickListener((parent, view, pos, id) -> {
            Row r = adapter.getItem(pos);
            if (r == null) return;
            if (!TextUtils.isEmpty(r.topicId)) {
                Intent i = new Intent(this, TopicActivity.class);
                i.putExtra("topicId", r.topicId);
                i.putExtra("topicName", r.topicName);
                startActivity(i);
            } else if (!TextUtils.isEmpty(r.url)) {
                Intent i = new Intent(this, WebActivity.class);
                i.putExtra("url", r.url); i.putExtra("title", r.title);
                startActivity(i);
            } else if (!TextUtils.isEmpty(r.kw)) {
                Intent i = new Intent(this, ForumActivity.class);
                i.putExtra("kw", r.kw);
                startActivity(i);
            } else if (!TextUtils.isEmpty(r.tid)) {
                Intent i = new Intent(this, DetailActivity.class);
                i.putExtra("tid", r.tid); i.putExtra("title", r.title);
                startActivity(i);
            }
        });
    }

    private interface Task { List<Row> run() throws Exception; }

    private void loadFeed(final boolean append) {
        if (feedLoading) return;
        feedLoading = true;
        if (!append) status.setText("首页推荐 加载中...");
        new Thread(() -> {
            try {
                // 优先 App 原生推荐接口（FluxTie 同款，免登录+cuid），服务端随机池，客户端去重
                final List<TiebaApi.ThreadItem> fresh = new ArrayList<>();
                int want = append ? 3 : 10;
                int loadType = append ? 2 : 1;
                int pg = feedPage;
                // 服务端每次随机，多请求几次收集够新内容
                for (int tries = 0; tries < 8 && fresh.size() < want; tries++) {
                    List<TiebaApi.ThreadItem> r;
                    try {
                        r = TiebaApi.getRecommendFeed(loadType, pg);
                    } catch (Exception appErr) {
                        r = TiebaApi.getFeedList(feedOffset + tries * 10);  // 回退 Web 接口
                    }
                    if (r.isEmpty()) break;
                    for (TiebaApi.ThreadItem t : r) {
                        if (feedSeenTids.add(t.tid)) fresh.add(t);
                    }
                    if (append) pg++;
                }
                final int nextPage = pg;
                handler.post(() -> {
                    if (!append) adapter.clear();
                    adapter.addAll(toRows(fresh));
                    adapter.notifyDataSetChanged();
                    feedPage = nextPage;
                    status.setText("首页推荐 · 共 " + adapter.getCount() + " 条 · 再点【首页推荐】换一批 · 上拉加载更多");
                    feedLoading = false;
                });
            } catch (Exception e) {
                handler.post(() -> { status.setText("首页推荐 失败：" + e.getMessage()); feedLoading = false; });
            }
        }).start();
    }

    private void run(String label, Task task) {
        status.setText(label + " 加载中...");
        new Thread(() -> {
            try {
                List<Row> rows = task.run();
                handler.post(() -> {
                    adapter.clear(); adapter.addAll(rows); adapter.notifyDataSetChanged();
                    status.setText(label + "：共 " + rows.size() + " 条");
                });
            } catch (Exception e) {
                handler.post(() -> status.setText(label + " 失败：" + e.getMessage()));
            }
        }).start();
    }

    private static List<Row> toRows(List<TiebaApi.ThreadItem> src) {
        List<Row> rows = new ArrayList<>();
        for (TiebaApi.ThreadItem t : src) {
            Row x = new Row();
            x.tid = t.tid; x.title = t.title;
            x.meta = (t.forum.isEmpty() ? "" : "吧:" + t.forum + " · ")
                    + (t.author.isEmpty() ? "" : t.author + " · ")
                    + (t.replyNum.isEmpty() ? "" : t.replyNum + "回复");
            x.summary = t.summary;
            x.imageUrls.addAll(t.imageUrls);
            rows.add(x);
        }
        return rows;
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private class ItemAdapter extends ArrayAdapter<Row> {
        ItemAdapter(Context c) { super(c, 0, new ArrayList<>()); }
        @Override public View getView(int pos, View cv, ViewGroup parent) {
            View v = cv;
            if (v == null) v = LayoutInflater.from(getContext()).inflate(R.layout.item_thread, parent, false);
            Row r = getItem(pos);
            ((TextView) v.findViewById(R.id.tTitle)).setText(r.title);
            TextView meta = v.findViewById(R.id.tMeta);
            meta.setOnClickListener(null);
            meta.setClickable(false);
            meta.setTextColor(0xFF888888);
            meta.setText(r.meta);
            ((TextView) v.findViewById(R.id.tSummary)).setText(r.summary);
            android.view.ViewGroup images = v.findViewById(R.id.tImages);
            ImageLoader.bindImages(images, r.imageUrls, null);  // 自动加载+点开看缓存大图
            return v;
        }
    }
}
