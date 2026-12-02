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
import android.widget.ImageView;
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
    private boolean noMore = false;  // 离线/到底后停止自动翻页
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
        HistoryManager.add(tid, getIntent().getStringExtra("title"));
        adapter = new PostAdapter(this);
        listView.setAdapter(adapter);
        listView.setOnScrollListener(new AbsListView.OnScrollListener() {
            @Override public void onScrollStateChanged(AbsListView view, int state) {}
            @Override public void onScroll(AbsListView view, int first, int visible, int total) {
                if (!loading && !noMore && total > 0 && first + visible >= total - 2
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
        Intent i = new Intent(this, FloorActivity.class);
        i.putExtra("tid", tid);
        i.putExtra("pid", post.pid);
        startActivity(i);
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
                    if (page == 1 && !r.isEmpty()) {
                        // 把首图+摘要写回历史，缓存被系统清理后也能离线展示
                        TiebaApi.PostItem first = r.get(0);
                        String img = first.imageUrls.isEmpty() ? "" : first.imageUrls.get(0);
                        String sum = first.content == null ? "" : first.content.replace("\n", " ").trim();
                        if (sum.length() > 100) sum = sum.substring(0, 100);
                        HistoryManager.add(tid, getIntent().getStringExtra("title"), img, sum);
                    }
                    String stat = "赞 " + TiebaApi.lastThreadAgree + " · 回复 " + TiebaApi.lastThreadReply
                            + " · 收藏 " + TiebaApi.lastThreadCollect;
                    if (r.isEmpty()) noMore = true;  // 没有更多楼层，停止自动翻页
                    status.setText(r.isEmpty() ? "暂无楼层 · " + stat
                            : stat + " · " + adapter.getCount() + " 楼 · 点楼层看楼中楼");
                    loading = false;
                });
            } catch (Exception e) {
                final int p = page;
                handler.post(() -> {
                    // 已有内容时加载下一页失败（如离线），静默处理，不清空已显示的帖子
                    if (adapter.getCount() > 0) {
                        if (p > 1) page--;
                        noMore = true;  // 离线加载下一页失败，停止继续翻页
                        status.setText("已加载 " + adapter.getCount() + " 楼 · 离线仅看已缓存内容");
                    } else {
                        String msg = e.getMessage() == null ? "" : e.getMessage();
                        String sum = getIntent().getStringExtra("summary");
                        String img = getIntent().getStringExtra("image");
                        if (!TextUtils.isEmpty(sum) || !TextUtils.isEmpty(img)) {
                            // 无缓存也无网络：用浏览历史里存的内容做离线预览，不再抛原始连接异常
                            TiebaApi.PostItem ph = new TiebaApi.PostItem();
                            ph.floor = "—"; ph.author = "离线预览";
                            ph.content = TextUtils.isEmpty(sum) ? "（仅保存了图片，联网后可查看正文）" : sum;
                            if (!TextUtils.isEmpty(img)) ph.imageUrls.add(img);
                            adapter.add(ph);
                            adapter.notifyDataSetChanged();
                            noMore = true;
                            status.setText("离线预览 · 该帖暂无缓存，联网后可加载完整帖子");
                        } else {
                            status.setText(msg.contains("网络连接失败") || msg.contains("resolve host")
                                    || msg.contains("Unable to") || msg.contains("Failed to connect")
                                    ? "当前无网络，且该帖未缓存，请联网后再看"
                                    : "加载失败：" + msg);
                        }
                    }
                    loading = false;
                });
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
            ((TextView) v.findViewById(R.id.pMeta)).setText((it.author == null ? "" : it.author)
                    + "  " + formatTime(it.time)
                    + (it.agreeNum.isEmpty() ? "" : "  👍" + it.agreeNum)
                    + (TextUtils.isEmpty(it.replyNum) || "0".equals(it.replyNum) ? "" : "  💬" + it.replyNum));
            ((TextView) v.findViewById(R.id.pContent)).setText(it.content);
            android.view.ViewGroup images = v.findViewById(R.id.pImages);
            ImageLoader.bindImages(images, it.imageUrls, null); // 点图看大图（默认行为）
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
