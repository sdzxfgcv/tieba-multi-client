package com.tieba.multi.client;

import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** 百度贴吧匿名浏览 API（PC 签名 JSON 接口，实测免登录可用） */
public final class TiebaApi {
    private static final String TAG = "TiebaApi";
    private static final String PC_SALT = "36770b1f34c9bbf2e7d1a99d2b82fa9e";
    private static final String UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
            + "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
    private static final String BASE = "https://tieba.baidu.com";

    public static class ThreadItem {
        public String tid, title, author, forum, summary, imageUrl, time, replyNum;
    }

    public static class PostItem {
        public String floor, author, time, content;
    }

    public static class ForumDir {
        public String name;
        public java.util.List<String> children = new ArrayList<>();
    }

    private TiebaApi() {}

    private static String md5(String s) throws Exception {
        MessageDigest md = MessageDigest.getInstance("MD5");
        byte[] bytes = md.digest(s.getBytes(StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) sb.append(String.format("%02x", b & 0xff));
        return sb.toString();
    }

    private static void sign(Map<String, String> d) throws Exception {
        List<String> keys = new ArrayList<>(d.keySet());
        Collections.sort(keys);
        StringBuilder sb = new StringBuilder();
        for (String k : keys) sb.append(k).append('=').append(d.get(k));
        sb.append(PC_SALT);
        d.put("sign", md5(sb.toString()));
    }

    private static String encode(Map<String, String> d) throws Exception {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : d.entrySet()) {
            if (sb.length() > 0) sb.append('&');
            sb.append(URLEncoder.encode(e.getKey(), "UTF-8"))
              .append('=').append(URLEncoder.encode(e.getValue(), "UTF-8"));
        }
        return sb.toString();
    }

    private static String request(String url, Map<String, String> params, boolean post) throws Exception {
        HttpURLConnection conn = null;
        try {
            String full = post ? url : (url + (params.isEmpty() ? "" : "?" + encode(params)));
            conn = (HttpURLConnection) new URL(full).openConnection();
            conn.setRequestMethod(post ? "POST" : "GET");
            conn.setConnectTimeout(20000);
            conn.setReadTimeout(25000);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", UA);
            conn.setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9");
            conn.setRequestProperty("Referer", "https://tieba.baidu.com/");
            if (post) {
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
                byte[] body = encode(params).getBytes(StandardCharsets.UTF_8);
                conn.setFixedLengthStreamingMode(body.length);
                OutputStream os = conn.getOutputStream();
                os.write(body);
                os.flush();
                os.close();
            }
            int code = conn.getResponseCode();
            BufferedReader br = new BufferedReader(new InputStreamReader(
                    code >= 400 ? conn.getErrorStream() : conn.getInputStream(), StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            br.close();
            if (code != 200) throw new IOException("HTTP " + code + ": " + sb.substring(0, Math.min(200, sb.length())));
            return sb.toString();
        } catch (Exception e) {
            Log.e(TAG, "request error", e);
            throw e;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static Map<String, String> base() {
        Map<String, String> d = new LinkedHashMap<>();
        d.put("subapp_type", "pc");
        d.put("_client_type", "20");
        return d;
    }

    /** 吧内帖子列表；pn 为页码（从 1 开始） */
    public static List<ThreadItem> getThreads(String kw, int pn) throws Exception {
        Map<String, String> d = base();
        d.put("kw", kw);
        d.put("pn", String.valueOf(pn));
        d.put("is_good", "0");
        d.put("cid", "");
        d.put("sort_type", "-1");
        d.put("is_newfrs", "1");
        d.put("is_newfeed", "1");
        d.put("rn", "30");
        d.put("rn_need", "30");
        d.put("tbs", "");
        sign(d);
        JSONObject j = new JSONObject(request(BASE + "/c/f/frs/page_pc", d, true));
        int err = j.optInt("error_code", -1);
        if (err != 0) throw new IOException("error_code=" + err + " " + j.optString("error_msg", ""));
        List<ThreadItem> list = new ArrayList<>();
        JSONArray feedList = j.optJSONObject("page_data").optJSONArray("feed_list");
        for (int i = 0; i < feedList.length(); i++) {
            JSONObject feed = feedList.optJSONObject(i).optJSONObject("feed");
            if (feed == null) continue;
            JSONObject bim = feed.optJSONObject("business_info_map");
            if (bim == null) continue;
            String tid = bim.optString("thread_id", "");
            if (tid.isEmpty() || "0".equals(tid)) continue;
            ThreadItem it = new ThreadItem();
            it.tid = tid;
            it.title = bim.optString("title", "");
            it.forum = bim.optString("forum_name", "");
            it.summary = bim.optString("abstract", "");
            it.replyNum = bim.optString("post_num", "");
            it.time = bim.optString("create_time", "");
            it.imageUrl = bim.optString("media_thumbnail_url", "");
            JSONArray comps = feed.optJSONArray("components");
            if (comps != null) {
                for (int c = 0; c < comps.length(); c++) {
                    JSONObject comp = comps.optJSONObject(c);
                    if (comp != null && "feed_head".equals(comp.optString("component"))) {
                        JSONArray main = comp.optJSONObject("feed_head").optJSONArray("main_data");
                        if (main != null && main.length() > 0) {
                            JSONObject t = main.optJSONObject(0).optJSONObject("text");
                            if (t != null) it.author = t.optString("text", "");
                        }
                        break;
                    }
                }
            }
            list.add(it);
        }
        return list;
    }

    /** 帖子详情：楼层列表 */
    public static List<PostItem> getPosts(String tid, int pn) throws Exception {
        Map<String, String> d = base();
        d.put("kz", tid);
        d.put("pn", String.valueOf(pn));
        d.put("rn", "30");
        sign(d);
        JSONObject j = new JSONObject(request(BASE + "/c/f/pb/page_pc", d, true));
        int err = j.optInt("error_code", -1);
        if (err != 0) throw new IOException("error_code=" + err + " " + j.optString("error_msg", ""));
        List<PostItem> list = new ArrayList<>();
        JSONArray posts = j.optJSONArray("post_list");
        for (int i = 0; i < posts.length(); i++) {
            JSONObject p = posts.optJSONObject(i);
            PostItem it = new PostItem();
            it.floor = p.optString("floor", "");
            it.time = p.optString("time", "");
            it.author = p.optString("author_name", "");
            if (it.author.isEmpty()) {
                String aid = p.optString("author_id", "");
                JSONArray users = j.optJSONArray("user_list");
                if (users != null) {
                    for (int u = 0; u < users.length(); u++) {
                        JSONObject user = users.optJSONObject(u);
                        if (user != null && aid.equals(user.optString("id", ""))) {
                            it.author = user.optString("name", "");
                            break;
                        }
                    }
                }
            }
            StringBuilder sb = new StringBuilder();
            JSONArray content = p.optJSONArray("content");
            if (content != null) {
                for (int k = 0; k < content.length(); k++) {
                    JSONObject c = content.optJSONObject(k);
                    if (c == null) continue;
                    int type = c.optInt("type", 0);
                    String text = c.optString("text", "");
                    if (type == 3) sb.append("[图片]").append(c.optString("origin_pic_url", text));
                    else if (type == 1) sb.append(text).append('(').append(c.optString("link", "")).append(')');
                    else sb.append(text);
                    sb.append('\n');
                }
            }
            it.content = sb.toString().trim();
            list.add(it);
        }
        return list;
    }

    /** 全吧搜索；st=0 帖子, fname 可为空 */
    public static List<ThreadItem> search(String word, int pn) throws Exception {
        Map<String, String> d = base();
        d.put("word", word);
        d.put("pn", String.valueOf(pn));
        d.put("rn", "30");
        d.put("st", "0");
        d.put("tt", "1");
        sign(d);
        JSONObject j = new JSONObject(request(BASE + "/c/s/searchpost", d, true));
        List<ThreadItem> list = new ArrayList<>();
        JSONArray posts = j.optJSONArray("post_list");
        if (posts == null) return list;
        for (int i = 0; i < posts.length(); i++) {
            JSONObject p = posts.optJSONObject(i);
            ThreadItem it = new ThreadItem();
            it.tid = p.optString("tid", "");
            it.title = p.optString("title", "");
            it.summary = p.optString("content", "");
            it.forum = p.optString("fname", "");
            it.time = p.optString("time", "");
            JSONObject author = p.optJSONObject("author");
            if (author != null) it.author = author.optString("name", "");
            list.add(it);
        }
        return list;
    }

    /** 贴吧目录（免签名 H5 接口） */
    public static List<ForumDir> getForumDir() throws Exception {
        String text = request(BASE + "/mo/q/common/getAllForumDir", new LinkedHashMap<String, String>(), false);
        JSONObject j = new JSONObject(text);
        List<ForumDir> list = new ArrayList<>();
        JSONObject data = j.optJSONObject("data");
        if (data == null) return list;
        java.util.Iterator<String> keys = data.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            JSONObject g = data.optJSONObject(key);
            if (g == null) continue;
            ForumDir fd = new ForumDir();
            fd.name = g.optString("level_1_name", "");
            JSONArray children = g.optJSONArray("level_2_name");
            if (children != null) {
                for (int i = 0; i < children.length(); i++) fd.children.add(children.optString(i));
            }
            list.add(fd);
        }
        return list;
    }
}
