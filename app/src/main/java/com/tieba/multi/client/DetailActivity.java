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
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class DetailActivity extends Activity {
    private ListView listView;
    private TextView title, status;
    private PostAdapter adapter;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private String tid;
    private int page = 1;
    private boolean loading = false;
    private static final SimpleDateFormat DF = new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_detail);
        tid = getIntent().getStringExtra("tid");
        title = findViewById(R.id.dTitle);
        status = findViewById(R.id.dStatus);
        listView = findViewById(R.id.dList);
        title.setText(getIntent().getStringExtra("title"));
        adapter = new PostAdapter(this);
        listView.setAdapter(adapter);
        listView.setOnScrollListener(new AbsListView.OnScrollListener() {
            @Override public void onScrollStateChanged(AbsListView view, int state) {}
            @Override public void onScroll(AbsListView view, int first, int visible, int total) {
                if (!loading && total > 0 && first + visible >= total - 2
                        && adapter.getCount() > 0 && !status.getText().toString().startsWith("加载中")) {
                    page++;
                    load();
                }
            }
        });
        listView.setOnItemClickListener((parent, view, pos, id) -> {
            TiebaApi.PostItem p = adapter.getItem(pos);
            if (p == null || TextUtils.isEmpty(p.pid)) return;
            showFloor(p);
        });
        load();
    }

    private void showFloor(TiebaApi.PostItem post) {
        status.setText("楼中楼加载中...");
        new Thread(() -> {
            try {
                List<TiebaApi.PostItem> r = TiebaApi.getFloor(tid, post.pid, 1);
                handler.post(() -> {
                    StringBuilder sb = new StringBuilder();
                    if (r.isEmpty()) sb.append("暂无楼中楼回复");
                    for (TiebaApi.PostItem x : r) {
                        sb.append(x.floor).append("楼 ").append(x.author).append("：")
                          .append(x.content).append("\n\n");
                    }
                    new android.app.AlertDialog.Builder(this)
                            .setTitle("#" + post.floor + " 的楼中楼")
                            .setMessage(sb.toString())
                            .setPositiveButton("关闭", null).show();
                    status.setText("已加载 " + adapter.getCount() + " 楼 · 点击楼层看楼中楼");
                });
            } catch (Exception e) {
                handler.post(() -> status.setText("楼中楼失败：" + e.getMessage()));
            }
        }).start();
    }

    private void load() {
        if (loading) return;
        loading = true;
        status.setText("加载中...");
        new Thread(() -> {
            try {
                List<TiebaApi.PostItem> r = TiebaApi.getPosts(tid, page);
                handler.post(() -> {
                    if (page == 1) adapter.clear();
                    adapter.addAll(r);
                    adapter.notifyDataSetChanged();
                    status.setText(r.isEmpty() ? "暂无楼层"
                            : "已加载 " + adapter.getCount() + " 楼 · 点击楼层看楼中楼");
                    loading = false;
                });
            } catch (Exception e) {
                final int p = page;
                handler.post(() -> { status.setText("加载失败：" + e.getMessage()); if (p > 1) page--; loading = false; });
            }
        }).start();
    }

    private class PostAdapter extends ArrayAdapter<TiebaApi.PostItem> {
        PostAdapter(Context c) { super(c, 0, new ArrayList<>()); }
        @Override
        public View getView(int pos, View convertView, ViewGroup parent) {
            View v = convertView;
            if (v == null) v = LayoutInflater.from(getContext()).inflate(R.layout.item_post, parent, false);
            TiebaApi.PostItem it = getItem(pos);
            ((TextView) v.findViewById(R.id.pFloor)).setText("#" + it.floor);
            ((TextView) v.findViewById(R.id.pMeta)).setText((it.author == null ? "" : it.author) + "  " + formatTime(it.time));
            ((TextView) v.findViewById(R.id.pContent)).setText(it.content);
            Button imgBtn = v.findViewById(R.id.pImageBtn);
            if (it.imageUrls.isEmpty() || TextUtils.isEmpty(it.imageUrls.get(0))) {
                imgBtn.setVisibility(View.GONE);
            } else {
                imgBtn.setVisibility(View.VISIBLE);
                imgBtn.setText("看图(" + it.imageUrls.size() + ")");
                imgBtn.setOnClickListener(b -> {
                    if (it.imageUrls.size() == 1) {
                        openImage(it.imageUrls.get(0));
                    } else {
                        final CharSequence[] arr = it.imageUrls.toArray(new CharSequence[0]);
                        new android.app.AlertDialog.Builder(DetailActivity.this)
                                .setTitle("选择图片")
                                .setItems(arr, (d, which) -> openImage(it.imageUrls.get(which)))
                                .show();
                    }
                });
            }
            return v;
        }
    }

    private void openImage(String url) {
        Intent i = new Intent(this, WebActivity.class);
        i.putExtra("url", url);
        i.putExtra("title", "查看图片");
        startActivity(i);
    }

    private static String formatTime(String ts) {
        try {
            long t = Long.parseLong(ts);
            if (t > 10000000000L) t /= 1000;
            return DF.format(new Date(t * 1000));
        } catch (Exception e) { return ""; }
    }
}
