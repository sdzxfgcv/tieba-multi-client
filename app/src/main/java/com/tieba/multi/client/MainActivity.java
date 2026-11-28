package com.tieba.multi.client;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.AbsListView;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private EditText input;
    private ListView listView;
    private TextView status;
    private HorizontalScrollView suggestScroll;
    private LinearLayout suggestBox;
    private Button btnForum, btnSearch, btnDir;
    private ThreadAdapter adapter;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int page = 1;
    private String currentKw = "";
    private String currentCid = "0";
    private boolean searchMode = false;
    private boolean loading = false;
    private Runnable suggestRunnable;
    private static final SimpleDateFormat DF = new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        input = findViewById(R.id.input);
        listView = findViewById(R.id.list);
        status = findViewById(R.id.status);
        suggestScroll = findViewById(R.id.suggestScroll);
        suggestBox = findViewById(R.id.suggestBox);
        btnForum = findViewById(R.id.btnForum);
        btnSearch = findViewById(R.id.btnSearch);
        btnDir = findViewById(R.id.btnDir);

        adapter = new ThreadAdapter(this);
        listView.setAdapter(adapter);

        // 从吧信息页跳转过来时自动加载该吧
        String initKw = getIntent().getStringExtra("kw");
        String initCid = getIntent().getStringExtra("cid");
        if (initKw != null && !initKw.isEmpty()) {
            input.setText(initKw);
            currentCid = (initCid == null || initCid.isEmpty()) ? "0" : initCid;
            searchMode = false; currentKw = initKw; page = 1;
            loadThreads();
        }

        btnForum.setOnClickListener(v -> {
            String kw = input.getText().toString().trim();
            if (kw.isEmpty()) { toast("请输入吧名"); return; }
            searchMode = false; currentKw = kw; currentCid = "0"; page = 1;
            loadThreads();
        });
        btnSearch.setOnClickListener(v -> {
            String kw = input.getText().toString().trim();
            if (kw.isEmpty()) { toast("请输入关键词"); return; }
            searchMode = true; currentKw = kw; page = 1;
            loadThreads();
        });
        btnDir.setOnClickListener(v -> startActivity(new Intent(this, DirActivity.class)));
        findViewById(R.id.btnMore).setOnClickListener(v -> startActivity(new Intent(this, MoreActivity.class)));
        findViewById(R.id.btnHistory).setOnClickListener(v -> startActivity(new Intent(this, HistoryActivity.class)));
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(final Editable s) {
                if (suggestRunnable != null) handler.removeCallbacks(suggestRunnable);
                final String q = s.toString().trim();
                if (q.isEmpty()) { suggestBox.removeAllViews(); suggestScroll.setVisibility(View.GONE); return; }
                suggestRunnable = () -> autoSuggest(q);
                handler.postDelayed(suggestRunnable, 500);
            }
        });
        input.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) { btnSearch.performClick(); return true; }
            return false;
        });
        listView.setOnScrollListener(new AbsListView.OnScrollListener() {
            @Override public void onScrollStateChanged(AbsListView view, int state) {}
            @Override public void onScroll(AbsListView view, int first, int visible, int total) {
                if (!loading && total > 0 && first + visible >= total - 2
                        && adapter.getCount() > 0 && !status.getText().toString().startsWith("加载中")) {
                    page++;
                    loadThreads();
                }
            }
        });
        listView.setOnItemClickListener((parent, view, pos, id) -> {
            TiebaApi.ThreadItem it = adapter.getItem(pos);
            if (it == null || TextUtils.isEmpty(it.tid)) return;
            Intent i = new Intent(this, DetailActivity.class);
            i.putExtra("tid", it.tid);
            i.putExtra("title", it.title);
            startActivity(i);
        });
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private void autoSuggest(final String q) {
        new Thread(() -> {
            try {
                final List<TiebaApi.SuggestItem> items = TiebaApi.getSuggestions(q);
                handler.post(() -> {
                    suggestBox.removeAllViews();
                    for (TiebaApi.SuggestItem it : items) {
                        Button b = new Button(this);
                        b.setText(it.name);
                        b.setTextSize(12);
                        b.setOnClickListener(v -> {
                            input.setText(it.name);
                            searchMode = false; currentKw = it.name; page = 1;
                            loadThreads();
                        });
                        suggestBox.addView(b);
                    }
                    suggestScroll.setVisibility(items.isEmpty() ? View.GONE : View.VISIBLE);
                });
            } catch (Exception e) {
                handler.post(() -> suggestScroll.setVisibility(View.GONE));
            }
        }).start();
    }

    private void loadThreads() {
        if (loading) return;
        loading = true;
        status.setText("加载中...");
        new Thread(() -> {
            try {
                List<TiebaApi.ThreadItem> r = searchMode
                        ? TiebaApi.search(currentKw, page) : TiebaApi.getThreads(currentKw, page, currentCid);
                handler.post(() -> {
                    if (page == 1) adapter.clear();
                    adapter.addAll(r);
                    adapter.notifyDataSetChanged();
                    status.setText(r.isEmpty() && page == 1 ? "无结果，可试试其他吧名/关键词"
                            : "共 " + adapter.getCount() + " 条 · 上拉加载更多 · 右上「更多」含热榜/联想等");
                    loading = false;
                });
            } catch (Exception e) {
                final int p = page;
                handler.post(() -> { status.setText("加载失败：" + e.getMessage()); if (p > 1) page--; loading = false; });
            }
        }).start();
    }

    private void showForumDir() {
        status.setText("加载贴吧目录...");
        new Thread(() -> {
            try {
                List<TiebaApi.ForumDir> dirs = TiebaApi.getForumDir();
                StringBuilder sb = new StringBuilder("贴吧目录（点吧名填入输入框）\n\n");
                for (TiebaApi.ForumDir d : dirs) {
                    sb.append("【").append(d.name).append("】\n");
                    for (String c : d.children) sb.append(c).append("  ");
                    sb.append("\n\n");
                }
                final String text = sb.toString();
                handler.post(() -> new android.app.AlertDialog.Builder(this)
                        .setTitle("贴吧目录")
                        .setMessage(text)
                        .setPositiveButton("关闭", null)
                        .show());
            } catch (Exception e) {
                handler.post(() -> status.setText("目录加载失败：" + e.getMessage()));
            }
        }).start();
    }

    private class ThreadAdapter extends ArrayAdapter<TiebaApi.ThreadItem> {
        ThreadAdapter(Context c) { super(c, 0, new ArrayList<>()); }
        @Override
        public View getView(int pos, View convertView, ViewGroup parent) {
            View v = convertView;
            if (v == null) v = LayoutInflater.from(getContext()).inflate(R.layout.item_thread, parent, false);
            TiebaApi.ThreadItem it = getItem(pos);
            ((TextView) v.findViewById(R.id.tTitle)).setText(it.title);
            ((TextView) v.findViewById(R.id.tMeta)).setText(
                    (TextUtils.isEmpty(it.forum) ? "" : "吧:" + it.forum + " · ")
                    + (TextUtils.isEmpty(it.author) ? "" : it.author + " · ")
                    + formatTime(it.time));
            TextView meta = v.findViewById(R.id.tMeta);
            meta.setTextColor(0xFF2B6CB0);
            if (!TextUtils.isEmpty(it.authorUid)) {
                meta.setClickable(true);
                meta.setFocusable(true);
                meta.setOnClickListener(m -> {
                    Intent i = new Intent(MainActivity.this, UserActivity.class);
                    i.putExtra("uid", it.authorUid);
                    startActivity(i);
                });
            } else {
                meta.setClickable(false);
                meta.setOnClickListener(null);
            }
            ((TextView) v.findViewById(R.id.tSummary)).setText(it.summary);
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
