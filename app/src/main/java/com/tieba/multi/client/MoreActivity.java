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

/** 更多免登录 API 功能：热榜/推荐/联想/用户资料/用户发帖/推荐吧/tbs */
public class MoreActivity extends Activity {
    private EditText input;
    private ListView listView;
    private TextView status;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private ItemAdapter adapter;

    private static class Row {
        String title, meta, summary, tid, url;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_more);
        input = findViewById(R.id.mInput);
        listView = findViewById(R.id.mList);
        status = findViewById(R.id.mStatus);
        adapter = new ItemAdapter(this);
        listView.setAdapter(adapter);

        findViewById(R.id.mTopic).setOnClickListener(v -> run("热榜话题", () -> {
            List<TiebaApi.TopicItem> r = TiebaApi.getTopicList();
            List<Row> rows = new ArrayList<>();
            for (TiebaApi.TopicItem t : r) {
                Row x = new Row();
                x.title = t.name;
                x.meta = "讨论 " + t.discussNum + " · 话题 #" + t.id;
                x.summary = t.desc;
                x.url = "https://tieba.baidu.com/hottopic/browse/hottopic?topic_id=" + t.id;
                rows.add(x);
            }
            return rows;
        }));
        findViewById(R.id.mFeed).setOnClickListener(v -> run("首页推荐", () -> {
            List<TiebaApi.ThreadItem> r = TiebaApi.getFeedList(1);
            return toRows(r);
        }));
        findViewById(R.id.mSuggest).setOnClickListener(v -> {
            final String q = input.getText().toString().trim();
            if (q.isEmpty()) { toast("请输入关键词"); return; }
            run("关键词联想", () -> {
                List<TiebaApi.SuggestItem> r = TiebaApi.getSuggestions(q);
                List<Row> rows = new ArrayList<>();
                for (TiebaApi.SuggestItem s : r) {
                    Row x = new Row();
                    x.title = s.name; x.meta = "fid=" + s.forumId + " · 成员 " + s.memberNum;
                    rows.add(x);
                }
                return rows;
            });
        });
        findViewById(R.id.mProfile).setOnClickListener(v -> {
            toast("用户资料接口在真机多需 BDUSS 登录态，匿名可能失败");
            final String uid = input.getText().toString().trim();
            if (uid.isEmpty()) { toast("请输入 uid（数字）"); return; }
            run("用户资料(需登录)", () -> {
                TiebaApi.UserProfile u = TiebaApi.getUserProfile(uid);
                List<Row> rows = new ArrayList<>();
                Row x = new Row();
                x.title = u.showName.isEmpty() ? u.name : u.showName;
                x.meta = u.gender + (u.age.isEmpty() ? "" : " · " + u.age + "岁");
                x.summary = "发帖 " + u.postNum + " · 获赞 " + u.agreeNum
                        + " · 粉丝 " + u.fans + " · 关注 " + u.follows
                        + (u.intro.isEmpty() ? "" : "\n" + u.intro);
                rows.add(x);
                return rows;
            });
        });
        findViewById(R.id.mUserPosts).setOnClickListener(v -> {
            toast("用户发帖接口在真机多需 BDUSS 登录态，匿名可能失败");
            final String uid = input.getText().toString().trim();
            if (uid.isEmpty()) { toast("请输入 uid（数字）"); return; }
            run("用户发帖(需登录)", () -> toRows(TiebaApi.getUserPosts(uid, 1)));
        });
        findViewById(R.id.mForumRec).setOnClickListener(v -> run("推荐吧", () -> {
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
        }));
        findViewById(R.id.mTbs).setOnClickListener(v -> run("匿名 tbs", () -> {
            List<Row> rows = new ArrayList<>();
            Row x = new Row(); x.title = TiebaApi.getTbs(); x.meta = "匿名 tbs token"; rows.add(x);
            return rows;
        }));

        listView.setOnItemClickListener((parent, view, pos, id) -> {
            Row r = adapter.getItem(pos);
            if (r == null) return;
            if (!TextUtils.isEmpty(r.url)) {
                startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(r.url)));
            } else if (!TextUtils.isEmpty(r.tid)) {
                Intent i = new Intent(this, DetailActivity.class);
                i.putExtra("tid", r.tid); i.putExtra("title", r.title);
                startActivity(i);
            }
        });
    }

    private interface Task { List<Row> run() throws Exception; }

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
            meta.setText(r.meta);
            ((TextView) v.findViewById(R.id.tSummary)).setText(r.summary);
            return v;
        }
    }
}
