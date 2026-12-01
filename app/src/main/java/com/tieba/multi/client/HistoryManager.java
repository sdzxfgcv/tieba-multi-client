package com.tieba.multi.client;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** 浏览历史：本地保存看过的帖子（不联网也能看列表） */
public final class HistoryManager {
    private static SharedPreferences prefs;
    private static final String KEY = "history";

    private HistoryManager() {}
    public static void init(Context ctx) {
        prefs = ctx.getSharedPreferences("tieba_history", Context.MODE_PRIVATE);
    }

    public static class Item {
        public String tid = "", title = "", summary = "";
        public java.util.List<String> imageUrls = new java.util.ArrayList<>();
    }

    public static void add(String tid, String title) {
        if (prefs == null || tid == null || tid.isEmpty()) return;
        try {
            List<Item> items = load();
            // 去重：已存在则移到最前
            List<Item> out = new ArrayList<>();
            out.add(new Item());
            out.get(0).tid = tid; out.get(0).title = title;
            for (Item it : items) if (!it.tid.equals(tid)) out.add(it);
            if (out.size() > 100) out = out.subList(0, 100);
            JSONArray arr = new JSONArray();
            for (Item it : out) {
                JSONObject o = new JSONObject();
                o.put("tid", it.tid); o.put("title", it.title);
                arr.put(o);
            }
            prefs.edit().putString(KEY, arr.toString()).apply();
        } catch (Exception ignore) {}
    }

    public static List<Item> load() {
        List<Item> list = new ArrayList<>();
        if (prefs == null) return list;
        try {
            String s = prefs.getString(KEY, "");
            if (s.isEmpty()) return list;
            JSONArray arr = new JSONArray(s);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                Item it = new Item();
                it.tid = o.optString("tid", "");
                it.title = o.optString("title", "");
                // 从已缓存的帖子数据读缩略图+摘要（离线可看）
                String[] preview = TiebaApi.getCachedPostPreview(it.tid);
                if (preview[0] != null && !preview[0].isEmpty()) it.imageUrls.add(preview[0]);
                it.summary = preview[1] == null ? "" : preview[1];
                list.add(it);
            }
        } catch (Exception ignore) {}
        return list;
    }
}
