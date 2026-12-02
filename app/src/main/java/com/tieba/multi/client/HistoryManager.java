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

    public static void add(String tid, String title) { add(tid, title, "", ""); }

    /** 记录历史；同时把首图与摘要存进历史，缓存文件被系统清掉后列表仍能离线展示 */
    public static void add(String tid, String title, String imageUrl, String summary) {
        if (prefs == null || tid == null || tid.isEmpty()) return;
        try {
            List<Item> items = load();
            String keepImg = "", keepSum = "";
            for (Item it : items) if (it.tid.equals(tid)) {
                keepImg = it.imageUrls.isEmpty() ? "" : it.imageUrls.get(0);
                keepSum = it.summary;
                break;
            }
            List<Item> out = new ArrayList<>();
            Item head = new Item();
            head.tid = tid; head.title = title == null ? "" : title;
            String img = (imageUrl == null || imageUrl.isEmpty()) ? keepImg : imageUrl;
            if (!img.isEmpty()) head.imageUrls.add(img);
            head.summary = (summary == null || summary.isEmpty()) ? keepSum : summary;
            out.add(head);
            for (Item it : items) if (!it.tid.equals(tid)) out.add(it);
            if (out.size() > 100) out = out.subList(0, 100);
            JSONArray arr = new JSONArray();
            for (Item it : out) {
                JSONObject o = new JSONObject();
                o.put("tid", it.tid); o.put("title", it.title);
                o.put("image", it.imageUrls.isEmpty() ? "" : it.imageUrls.get(0));
                o.put("summary", it.summary);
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
                it.summary = o.optString("summary", "");
                String storedImg = o.optString("image", "");
                if (!storedImg.isEmpty()) it.imageUrls.add(storedImg);
                // 历史里没存过（老版本记录）时，再从帖子缓存文件补图/摘要
                String[] preview = TiebaApi.getCachedPostPreview(it.tid);
                if (it.imageUrls.isEmpty() && preview[0] != null && !preview[0].isEmpty())
                    it.imageUrls.add(preview[0]);
                if (it.summary.isEmpty() && preview[1] != null) it.summary = preview[1];
                list.add(it);
            }
        } catch (Exception ignore) {}
        return list;
    }
}
