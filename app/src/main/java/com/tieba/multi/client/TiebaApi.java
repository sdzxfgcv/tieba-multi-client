package com.tieba.multi.client;

import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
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
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 百度贴吧匿名浏览 API（实测免登录可用接口全量集合） */
public final class TiebaApi {
    private static final String TAG = "TiebaApi";
    private static final String PC_SALT = "36770b1f34c9bbf2e7d1a99d2b82fa9e";
    private static final String APP_SALT = "tiebaclient!!!";
    private static final String UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
            + "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
    private static final String BASE = "https://tieba.baidu.com";
    private static final String APPBASE = "https://c.tieba.baidu.com";

    public static class ThreadItem {
        public String tid = "", title = "", author = "", forum = "", summary = "", imageUrl = "", time = "", replyNum = "";
        public String authorUid = "", authorPortrait = "";
        public java.util.List<String> imageUrls = new ArrayList<>();
    }
    public static class PostItem {
        public String floor = "", author = "", time = "", content = "", pid = "";
        public String agreeNum = "", replyNum = "";
        public java.util.List<String> imageUrls = new ArrayList<>();
    }
    public static class ForumDir {
        public String name = "";
        public java.util.List<String> children = new ArrayList<>();
    }
    public static class TopicItem {
        public String id = "", name = "", desc = "", picUrl = "", discussNum = "";
    }
    public static class UserProfile {
        public String name = "", showName = "", avatar = "", gender = "", age = "", postNum = "", agreeNum = "", fans = "", follows = "", intro = "";
        public String ip = "", level = "", levelScore = "", vipLevel = "", formerName = "", bgPic = "";
        public String latestTitle = "", latestContent = "";
        public java.util.List<String> latestImages = new ArrayList<>();
    }
    public static class ForumInfo {
        public String name = "", id = "", slogan = "", firstClass = "", secondClass = "";
        public String memberNum = "", postNum = "", threadNum = "", avatar = "", managers = "", goodClasses = "";
        public java.util.List<String> classIds = new ArrayList<>();
        public java.util.List<String> classNames = new ArrayList<>();
    }
    public static class SuggestItem {
        public String name = "", forumId = "", memberNum = "";
    }

    private TiebaApi() {}

    private static String md5(String s, boolean upper) throws Exception {
        MessageDigest md = MessageDigest.getInstance("MD5");
        byte[] bytes = md.digest(s.getBytes(StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) sb.append(String.format("%02x", b & 0xff));
        return upper ? sb.toString().toUpperCase() : sb.toString();
    }

    private static void sign(Map<String, String> d, String salt, boolean upper) throws Exception {
        List<String> keys = new ArrayList<>(d.keySet());
        Collections.sort(keys);
        StringBuilder sb = new StringBuilder();
        for (String k : keys) {
            String v = d.get(k);
            if (v == null) continue;
            sb.append(k).append('=').append(v);
        }
        sb.append(salt);
        d.put("sign", md5(sb.toString(), upper));
    }
    private static void signPc(Map<String, String> d) throws Exception { sign(d, PC_SALT, false); }
    private static void signApp(Map<String, String> d) throws Exception { sign(d, APP_SALT, true); }

    private static String encode(Map<String, String> d) throws Exception {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : d.entrySet()) {
            if (e.getValue() == null) continue;
            if (sb.length() > 0) sb.append('&');
            sb.append(URLEncoder.encode(e.getKey(), "UTF-8"))
              .append('=').append(URLEncoder.encode(e.getValue(), "UTF-8"));
        }
        return sb.toString();
    }

    /** 多域名自动切换（FluxTie 同款思路）：c.tieba.baidu.com 优先，tieba.baidu.com / http 作兜底。
     *  部分设备 DNS 会把 tieba.baidu.com 解析到不可达 IP（如 14.215.182.28:443），
     *  换域名或换协议后同一个接口通常就能通。签名只依赖参数与路径，换 host 不需要重签。 */
    private static String request(String url, Map<String, String> params, boolean post) throws Exception {
        String path = url;
        String originalHost = BASE;
        try {
            URL u = new URL(url);
            path = u.getPath();
            originalHost = u.getProtocol() + "://" + u.getHost();
        } catch (Exception ignore) {}

        List<String> hosts = new ArrayList<>();
        if (originalHost.startsWith("http://")) hosts.add(originalHost); // 明文接口（tbs）优先原样
        hosts.add("https://c.tieba.baidu.com");      // FluxTie / TiebaLite 主 API 域名
        hosts.add("http://c.tieba.baidu.com");       // FluxTie 大量接口实际走 80 端口
        if (!originalHost.startsWith("http://")) hosts.add(originalHost);
        hosts.add("https://tieba.baidu.com");
        hosts.add("http://tieba.baidu.com");
        List<String> candidates = new ArrayList<>();
        for (String h : hosts) if (!candidates.contains(h)) candidates.add(h);

        Exception last = null;
        for (String host : candidates) {
            HttpURLConnection conn = null;
            try {
                String full = host + path + (post || params.isEmpty() ? "" : "?" + encode(params));
                conn = (HttpURLConnection) new URL(full).openConnection();
                conn.setRequestMethod(post ? "POST" : "GET");
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(16000);
                conn.setInstanceFollowRedirects(true);
                conn.setUseCaches(false);
                conn.setRequestProperty("Cache-Control", "no-cache");
                conn.setRequestProperty("User-Agent", UA);
                conn.setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9");
                conn.setRequestProperty("Referer", "https://tieba.baidu.com/");
                if (post) {
                    conn.setDoOutput(true);
                    conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
                    byte[] body = encode(params).getBytes(StandardCharsets.UTF_8);
                    conn.setFixedLengthStreamingMode(body.length);
                    OutputStream os = conn.getOutputStream();
                    os.write(body); os.flush(); os.close();
                }
                int code = conn.getResponseCode();
                BufferedReader br = new BufferedReader(new InputStreamReader(
                        code >= 400 ? conn.getErrorStream() : conn.getInputStream(), StandardCharsets.UTF_8));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
                br.close();
                if (code != 200) throw new IOException("HTTP " + code + ": " + sb.substring(0, Math.min(200, sb.length())));
                if (sb.indexOf("百度安全验证") >= 0) throw new IOException("触发百度安全验证，请稍后重试");
                lastHost = host;
                return sb.toString();
            } catch (Exception e) {
                last = e;
                Log.w(TAG, "request failed on " + host + ": " + e.getMessage());
            } finally {
                if (conn != null) conn.disconnect();
            }
        }
        if (last instanceof java.net.ConnectException || last instanceof java.net.SocketTimeoutException
                || last instanceof java.net.UnknownHostException || last instanceof java.net.SocketException) {
            throw new IOException("网络连接失败（已尝试 c.tieba.baidu.com / tieba.baidu.com 多个域名），请检查网络后重试", last);
        }
        throw last;
    }

    /** 最后一次成功使用的域名，供界面显示网络状态 */
    public static String lastHost = "";

    private static Map<String, String> base() {
        Map<String, String> d = new LinkedHashMap<>();
        d.put("subapp_type", "pc");
        d.put("_client_type", "20");
        return d;
    }
    private static Map<String, String> appBase() {
        Map<String, String> d = new LinkedHashMap<>();
        d.put("_client_type", "2");
        d.put("_client_version", "12.64.1.1");
        return d;
    }
    private static void checkError(JSONObject j) throws IOException {
        int err = j.optInt("error_code", 0);
        if (err != 0) throw new IOException("error_code=" + err + " " + j.optString("error_msg", ""));
    }

    /** 1. 吧内帖子列表（全部） */
    public static List<ThreadItem> getThreads(String kw, int pn) throws Exception {
        return getThreads(kw, pn, "0");
    }

    /** 吧内帖子列表（按分类 cid；"0"=全部） */
    public static List<ThreadItem> getThreads(String kw, int pn, String cid) throws Exception {
        Map<String, String> d = base();
        d.put("kw", kw); d.put("pn", String.valueOf(pn));
        d.put("is_good", "0"); d.put("cid", cid == null || cid.isEmpty() ? "0" : cid);
        d.put("sort_type", "-1");
        d.put("is_newfrs", "1"); d.put("is_newfeed", "1");
        d.put("rn", "30"); d.put("rn_need", "30"); d.put("tbs", "");
        signPc(d);
        JSONObject j = new JSONObject(request(BASE + "/c/f/frs/page_pc", d, true));
        checkError(j);
        List<ThreadItem> list = new ArrayList<>();
        JSONObject pd = j.optJSONObject("page_data");
        JSONArray feedList = pd == null ? null : pd.optJSONArray("feed_list");
        if (feedList == null) return list;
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
            it.authorUid = bim.optString("user_id", "");
            it.authorPortrait = bim.optString("portrait", "");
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

    /** 复用：解析 content 数组，文本+图片，图片 URL 存入 imageUrls */
    private static String parseContent(JSONArray content, java.util.List<String> imageUrls) {
        StringBuilder sb = new StringBuilder();
        if (content == null) return "";
        for (int k = 0; k < content.length(); k++) {
            JSONObject c = content.optJSONObject(k);
            if (c == null) continue;
            int type = c.optInt("type", 0);
            String text = c.optString("text", "");
            if (type == 3) {
                // 显示用小图 cdn_src（压缩），点开看大图用 origin_src/big_cdn_src
                String img = c.optString("cdn_src", "");
                if (img.isEmpty()) img = c.optString("small_pic", "");
                if (img.isEmpty()) img = c.optString("cdn_src_active", "");
                if (img.isEmpty()) img = c.optString("big_cdn_src", "");
                if (img.isEmpty()) img = c.optString("origin_src", "");
                if (img.isEmpty()) img = c.optString("src", "");
                // 大图地址单独存（点开看原图），用 ||| 拼接在 URL 后
                String big = c.optString("origin_src", "");
                if (big.isEmpty()) big = c.optString("big_cdn_src", "");
                if (!big.isEmpty() && !big.equals(img)) img = img + "|||" + big;
                imageUrls.add(img);
                sb.append("[图片").append(imageUrls.size()).append("]");
            } else if (type == 2) {
                // 表情：c 是中文名（呵呵/笑眼/滑稽），text 是英文代号
                String emoji = c.optString("c", "");
                if (emoji.isEmpty()) emoji = c.optString("text", "");
                sb.append("[").append(emoji).append("]");
            } else if (type == 1) {
                sb.append(text.isEmpty() ? "链接" : text).append('(').append(c.optString("link", "")).append(')');
            } else {
                sb.append(text);
            }
            sb.append('\n');
        }
        return sb.toString().trim();
    }

    public static String lastThreadAgree = "", lastThreadReply = "", lastThreadCollect = "";
    private static File dataCacheDir;
    public static void initDataCache(android.content.Context ctx) {
        dataCacheDir = new File(ctx.getCacheDir(), "tieba_data");
        if (!dataCacheDir.exists()) dataCacheDir.mkdirs();
    }
    private static String cacheKey(String tag) {
        try {
            byte[] b = MessageDigest.getInstance("MD5").digest(tag.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte x : b) sb.append(String.format("%02x", x & 0xff));
            return sb.toString();
        } catch (Exception e) { return Integer.toHexString(tag.hashCode()); }
    }
    private static void saveCache(String key, String json) {
        if (dataCacheDir == null) return;
        try {
            FileOutputStream os = new FileOutputStream(new File(dataCacheDir, key + ".json"));
            os.write(json.getBytes(StandardCharsets.UTF_8)); os.close();
        } catch (Exception ignore) {}
    }
    private static String loadCache(String key) {
        if (dataCacheDir == null) return null;
        try {
            File f = new File(dataCacheDir, key + ".json");
            if (!f.exists()) return null;
            byte[] b = java.nio.file.Files.readAllBytes(f.toPath());
            return new String(b, StandardCharsets.UTF_8);
        } catch (Exception e) { return null; }
    }

    /** 从本地缓存读取帖子的缩略图+摘要（浏览历史离线显示用） */
    public static String[] getCachedPostPreview(String tid) {
        String key = cacheKey("posts_" + tid + "_1");
        String raw = loadCache(key);
        if (raw == null) return new String[]{"", ""};
        try {
            JSONObject j = new JSONObject(raw);
            // 主楼正文在 first_floor（post_list 从 3 楼开始，不含主楼！）
            JSONObject first = j.optJSONObject("first_floor");
            if (first == null) {
                JSONArray posts = j.optJSONArray("post_list");
                first = posts != null && posts.length() > 0 ? posts.optJSONObject(0) : null;
            }
            if (first == null) return new String[]{"", ""};
            List<String> imgs = new ArrayList<>();
            String content = parseContent(first.optJSONArray("content"), imgs);
            String img = imgs.isEmpty() ? "" : imgs.get(0);
            String summary = content.replace("\n", " ").trim();
            if (summary.length() > 100) summary = summary.substring(0, 100);
            return new String[]{img, summary};
        } catch (Exception e) { return new String[]{"", ""}; }
    }

    /** 2. 帖子详情楼层（网络失败时读缓存，支持离线查看） */
    public static List<PostItem> getPosts(String tid, int pn) throws Exception {
        Map<String, String> d = base();
        d.put("kz", tid); d.put("pn", String.valueOf(pn)); d.put("rn", "30");
        signPc(d);
        String cacheKey = cacheKey("posts_" + tid + "_" + pn);
        String raw;
        Exception netError = null;
        try {
            raw = request(BASE + "/c/f/pb/page_pc", d, true);
            saveCache(cacheKey, raw);  // 成功写缓存
        } catch (Exception e) {
            netError = e;
            raw = loadCache(cacheKey); // 失败读缓存（离线可看）
        }
        if (raw == null) {
            // PC 接口不可用且无缓存：改用 FluxTie(MiniTiebaApi) 同款 APP 详情接口兜底
            try {
                return getPostsApp(tid, pn);
            } catch (Exception appErr) {
                if (netError != null) throw netError;
                throw appErr;
            }
        }
        JSONObject j = new JSONObject(raw);
        JSONObject thread = j.optJSONObject("thread");
        if (thread != null) {
            lastThreadAgree = thread.optString("agree_num", "0");
            lastThreadReply = thread.optString("reply_num", "0");
            lastThreadCollect = thread.optString("collect_num", "0");
        }
        checkError(j);
        List<PostItem> list = new ArrayList<>();
        // 主楼：post_list 从 3 楼开始，1楼楼主正文在 first_floor，必须单独解析并放到第一位
        JSONObject first = j.optJSONObject("first_floor");
        if (first != null) {
            PostItem main = new PostItem();
            main.floor = "1";
            main.time = first.optString("time", "");
            main.pid = first.optString("id", "");
            JSONObject agree = first.optJSONObject("agree");
            if (agree != null) main.agreeNum = agree.optString("agree_num", "0");
            main.replyNum = first.optString("sub_post_number", "0");
            main.author = first.optString("author_name", "");
            if (main.author.isEmpty()) {
                String aid = first.optString("author_id", "");
                JSONArray users = j.optJSONArray("user_list");
                if (users != null) {
                    for (int u = 0; u < users.length(); u++) {
                        JSONObject user = users.optJSONObject(u);
                        if (user != null && aid.equals(user.optString("id", ""))) {
                            main.author = user.optString("name", ""); break;
                        }
                    }
                }
            }
            main.content = parseContent(first.optJSONArray("content"), main.imageUrls);
            list.add(main);
        }
        JSONArray posts = j.optJSONArray("post_list");
        if (posts == null) return list;
        for (int i = 0; i < posts.length(); i++) {
            JSONObject p = posts.optJSONObject(i);
            PostItem it = new PostItem();
            it.floor = p.optString("floor", "");
            it.time = p.optString("time", "");
            it.pid = p.optString("id", "");
            JSONObject agree = p.optJSONObject("agree");
            if (agree != null) it.agreeNum = agree.optString("agree_num", "0");
            it.replyNum = p.optString("sub_post_number", p.optString("subpost_num", "0"));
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
            JSONArray content = p.optJSONArray("content");
            it.content = parseContent(content, it.imageUrls);
            list.add(it);
        }
        return list;
    }

    /** FluxTie MiniTiebaApi 同款 APP 详情接口：c.tieba.baidu.com/c/f/pb/page
     *  PC page_pc 失败时的备用数据源；post_list 从第 1 楼开始，没有 first_floor 字段。 */
    private static List<PostItem> getPostsApp(String tid, int pn) throws Exception {
        Map<String, String> d = appBase();
        d.put("kz", tid); d.put("pn", String.valueOf(pn)); d.put("rn", "30");
        d.put("cuid", getCuid());
        signApp(d);
        String raw = request(APPBASE + "/c/f/pb/page", d, true);
        JSONObject j = new JSONObject(raw);
        checkError(j);
        saveCache(cacheKey("posts_" + tid + "_" + pn), raw);
        JSONObject thread = j.optJSONObject("thread");
        if (thread != null) {
            lastThreadAgree = thread.optString("agree_num", "0");
            lastThreadReply = thread.optString("reply_num", "0");
            lastThreadCollect = thread.optString("collect_num", "0");
        }
        List<PostItem> list = new ArrayList<>();
        JSONArray posts = j.optJSONArray("post_list");
        if (posts == null) return list;
        JSONArray users = j.optJSONArray("user_list");
        for (int i = 0; i < posts.length(); i++) {
            JSONObject p = posts.optJSONObject(i);
            if (p == null) continue;
            PostItem it = new PostItem();
            it.floor = p.optString("floor", "");
            it.time = p.optString("time", "");
            it.pid = p.optString("id", "");
            JSONObject agree = p.optJSONObject("agree");
            if (agree != null) it.agreeNum = agree.optString("agree_num", "0");
            it.replyNum = p.optString("sub_post_number", p.optString("subpost_num", "0"));
            it.author = p.optString("author_name", "");
            if (it.author.isEmpty()) {
                String aid = p.optString("author_id", "");
                if (users != null) for (int u = 0; u < users.length(); u++) {
                    JSONObject user = users.optJSONObject(u);
                    if (user != null && aid.equals(user.optString("id", ""))) {
                        it.author = user.optString("name_show", user.optString("name", ""));
                        break;
                    }
                }
            }
            it.content = parseContent(p.optJSONArray("content"), it.imageUrls);
            list.add(it);
        }
        return list;
    }

    /** 3. 全吧搜索 */
    public static List<ThreadItem> search(String word, int pn) throws Exception {
        Map<String, String> d = base();
        d.put("word", word); d.put("pn", String.valueOf(pn));
        d.put("rn", "30"); d.put("st", "0"); d.put("tt", "1");
        signPc(d);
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

    /** 4. 贴吧目录 */
    public static List<ForumDir> getForumDir() throws Exception {
        String text = request(BASE + "/mo/q/common/getAllForumDir", new LinkedHashMap<String, String>(), false);
        JSONObject j = new JSONObject(text);
        List<ForumDir> list = new ArrayList<>();
        JSONObject data = j.optJSONObject("data");
        if (data == null) return list;
        java.util.Iterator<String> keys = data.keys();
        while (keys.hasNext()) {
            JSONObject g = data.optJSONObject(keys.next());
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

    /** 5. 关键词联想 */
    public static List<SuggestItem> getSuggestions(String word) throws Exception {
        Map<String, String> p = new LinkedHashMap<>();
        p.put("query", word); p.put("ie", "UTF-8");
        JSONObject j = new JSONObject(request(BASE + "/suggestion", p, false));
        List<SuggestItem> list = new ArrayList<>();
        JSONObject qm = j.optJSONObject("query_match");
        JSONArray data = qm == null ? null : qm.optJSONArray("search_data");
        if (data == null) return list;
        for (int i = 0; i < data.length(); i++) {
            JSONObject x = data.optJSONObject(i);
            SuggestItem it = new SuggestItem();
            it.name = x.optString("fname", "");
            it.forumId = x.optString("forum_id", "");
            it.memberNum = x.optString("member_num", "");
            list.add(it);
        }
        return list;
    }

    /** 6. 热门话题榜 */
    public static List<TopicItem> getTopicList() throws Exception {
        Map<String, String> d = base();
        signPc(d);
        JSONObject j = new JSONObject(request(BASE + "/c/f/recommend/topicList", d, true));
        checkError(j);
        List<TopicItem> list = new ArrayList<>();
        JSONObject bang = j.optJSONObject("topic_bang");
        JSONArray data = bang == null ? null : bang.optJSONArray("topic_list");
        if (data == null) return list;
        for (int i = 0; i < data.length(); i++) {
            JSONObject x = data.optJSONObject(i);
            TopicItem it = new TopicItem();
            it.id = x.optString("topic_id", "");
            it.name = x.optString("topic_name", "");
            it.desc = x.optString("topic_desc", "");
            it.picUrl = x.optString("topic_pic", "");
            it.discussNum = x.optString("discuss_num", "");
            list.add(it);
        }
        return list;
    }

    /** 6b. 话题下的帖子列表（原生 JSON 接口，免签名；page 从 1 开始） */
    public static List<ThreadItem> getTopicThreads(String topicId, int page) throws Exception {
        Map<String, String> p = new LinkedHashMap<>();
        p.put("topic_id", topicId);
        p.put("page", String.valueOf(page));
        p.put("num", "30");
        // 注意：不要传 topic_name，否则服务端返回 HTML 页面
        String text = request(BASE + "/mo/q/hotMessage/thread", p, false);
        JSONObject j = new JSONObject(text);
        List<ThreadItem> list = new ArrayList<>();
        JSONObject data = j.optJSONObject("data");
        JSONArray threads = data == null ? null : data.optJSONArray("thread_list");
        if (threads == null) return list;
        for (int i = 0; i < threads.length(); i++) {
            JSONObject t = threads.optJSONObject(i);
            if (t == null) continue;
            ThreadItem it = new ThreadItem();
            it.tid = String.valueOf(t.optLong("thread_id", 0));
            it.title = t.optString("title", "");
            it.author = t.optString("name_show", "");
            if (it.author.isEmpty()) it.author = t.optString("user_name", "");
            it.authorUid = String.valueOf(t.optLong("user_id", 0));
            it.forum = t.optString("forum_name", "");
            it.summary = t.optString("abstract", "");
            it.time = String.valueOf(t.optLong("create_time", 0));
            it.replyNum = t.optString("freq_num", "0");
            // 图片
            JSONArray media = t.optJSONArray("media");
            if (media != null && media.length() > 0) {
                JSONObject m = media.optJSONObject(0);
                if (m != null) {
                    String img = m.optString("big_pic", "");
                    if (img.isEmpty()) img = m.optString("small_pic", "");
                    if (img.isEmpty()) img = m.optString("water_pic", "");
                    it.imageUrl = img;
                }
            }
            list.add(it);
        }
        return list;
    }

    /** 7. 用户资料 */
    public static UserProfile getUserProfile(String uid) throws Exception {
        Map<String, String> d = appBase();
        d.put("uid", uid); d.put("need_post_count", "1");
        signApp(d);
        JSONObject j = new JSONObject(request(APPBASE + "/c/u/user/profile", d, true));
        checkError(j);
        UserProfile u = new UserProfile();
        JSONObject user = j.optJSONObject("user");
        if (user != null) {
            u.name = user.optString("name", "");
            u.showName = user.optString("show_nickname", "");
            u.avatar = user.optString("iconurl", "");
            if (u.avatar.isEmpty()) u.avatar = user.optString("portrait", "");
            u.gender = "1".equals(user.optString("sex", "")) ? "男" : "女";
            u.age = user.optString("age", "");
            u.postNum = user.optString("post_num", "");
            u.agreeNum = user.optString("total_agree_num", "");
            u.fans = user.optString("fans_num", "");
            u.follows = user.optString("follow_num", "");
            u.intro = user.optString("intro", "");
            u.ip = user.optString("ip_address", "");
            JSONObject growth = user.optJSONObject("user_growth");
            if (growth != null) {
                u.level = growth.optString("level_id", "");
                u.levelScore = growth.optString("score", "");
            }
            JSONObject vip = user.optJSONObject("vipInfo");
            if (vip != null) u.vipLevel = vip.optString("v_level", "");
            JSONObject former = user.optJSONObject("former_name_info");
            if (former != null) u.formerName = former.optString("former_name", "");
            u.bgPic = user.optString("bg_pic", "");
            // 最新动态
            JSONArray posts = j.optJSONArray("post_list");
            if (posts != null && posts.length() > 0) {
                u.latestTitle = posts.optJSONObject(0).optString("title", "");
            }
            JSONArray dyn = j.optJSONArray("newest_dynamic_list");
            if (dyn != null && dyn.length() > 0) {
                JSONArray rich = dyn.optJSONObject(0).optJSONArray("rich_abstract");
                if (rich != null) {
                    for (int i = 0; i < rich.length(); i++) {
                        JSONObject c = rich.optJSONObject(i);
                        if (c == null) continue;
                        if (c.has("src")) u.latestImages.add(c.optString("src", ""));
                        else u.latestContent += c.optString("text", "");
                    }
                }
            }
        }
        return u;
    }

    /** 8. 用户发帖 */
    public static List<ThreadItem> getUserPosts(String uid, int pn) throws Exception {
        Map<String, String> d = appBase();
        d.put("uid", uid); d.put("pn", String.valueOf(pn)); d.put("rn", "20");
        signApp(d);
        JSONObject j = new JSONObject(request(APPBASE + "/c/u/feed/userpost", d, true));
        checkError(j);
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
            list.add(it);
        }
        return list;
    }

    /** 9. 楼中楼 */
    /** 楼中楼评论总数（getFloor 更新） */
    public static int lastFloorReplyNum = 0;

    /** 楼中楼：必须用 PC 接口！APP 接口(_client_type=2)会把图片降级成纯文本"[图片]"，无法看图 */
    public static List<PostItem> getFloor(String tid, String pid, int pn) throws Exception {
        Map<String, String> d = base();  // subapp_type=pc + _client_type=20，与帖子详情同套
        d.put("kz", tid); d.put("pid", pid);
        d.put("pn", String.valueOf(pn)); d.put("rn", "30");
        signPc(d);
        String cacheKey = cacheKey("floor_" + tid + "_" + pid + "_" + pn);
        String raw;
        try {
            raw = request(BASE + "/c/f/pb/floor", d, true);
            saveCache(cacheKey, raw);
        } catch (Exception e) {
            raw = loadCache(cacheKey);
            if (raw == null) throw e;
        }
        JSONObject j = new JSONObject(raw);
        checkError(j);
        lastFloorReplyNum = j.optInt("subpost_num", 0);
        List<PostItem> list = new ArrayList<>();
        JSONArray subs = j.optJSONArray("subpost_list");
        if (subs == null) return list;
        for (int i = 0; i < subs.length(); i++) {
            JSONObject p = subs.optJSONObject(i);
            PostItem it = new PostItem();
            it.floor = String.valueOf(i + 1);
            it.time = p.optString("time", "");
            it.author = p.optString("author_name", "");
            if (it.author.isEmpty()) {
                JSONObject au = p.optJSONObject("author");
                if (au != null) it.author = au.optString("name", au.optString("name_show", ""));
            }
            it.content = parseContent(p.optJSONArray("content"), it.imageUrls);
            list.add(it);
        }
        return list;
    }

    /**
     * 首页推荐（App 原生接口，FluxTie/TiebaLite 同款）：免登录，靠固定 cuid 设备标识拿到推荐。
     * 实测：只需带一个固定的 cuid 参数（App salt 签名），匿名即可返回 11~13 条 thread_list，
     * 且相同参数连续请求返回不同内容（服务端随机池）。Web feedlist 作为回退。
     * @param loadType 1=刷新  2=加载更多
     */
    public static List<ThreadItem> getRecommendFeed(int loadType, int pn) throws Exception {
        Map<String, String> d = new LinkedHashMap<>();
        d.put("_client_type", "2");
        d.put("_client_version", "8.0.8.0");
        d.put("load_type", String.valueOf(loadType));
        d.put("pn", String.valueOf(pn));
        d.put("q_type", "1");
        d.put("page_thread_count", "15");
        d.put("tag_code", "0");
        d.put("need_tags", "0");
        d.put("request_time", String.valueOf(System.currentTimeMillis()));
        d.put("cuid", getCuid());   // 关键：固定设备标识，匿名个性化的必要条件
        signApp(d);  // APP_SALT=tiebaclient!!!，MD5 大写
        String raw = request("https://c.tieba.baidu.com/c/f/excellent/personalized", d, true);
        JSONObject j = new JSONObject(raw);
        checkError(j);
        List<ThreadItem> list = new ArrayList<>();
        JSONArray threads = j.optJSONArray("thread_list");
        if (threads == null) return list;
        for (int i = 0; i < threads.length(); i++) {
            JSONObject t = threads.optJSONObject(i);
            if (t == null) continue;
            ThreadItem it = new ThreadItem();
            it.tid = t.optString("id", t.optString("tid", ""));
            it.title = t.optString("title", "");
            it.forum = t.optString("fname", "");
            it.author = t.optString("author_name", "");
            it.replyNum = t.optString("reply_num", "");
            it.time = t.optString("last_time_int", t.optString("create_time", ""));
            // 摘要：abstract / first_post_content 都是 content 数组，复用 parseContent 拿文本+首图
            StringBuilder sum = new StringBuilder();
            List<String> imgs = new ArrayList<>();
            JSONArray[] contents = { t.optJSONArray("abstract"), t.optJSONArray("first_post_content") };
            for (JSONArray content : contents) {
                String txt = parseContent(content, imgs);
                if (!txt.isEmpty() && sum.length() == 0) sum.append(txt);
            }
            it.summary = sum.toString().replace("\n", " ").trim();
            if (it.summary.length() > 100) it.summary = it.summary.substring(0, 100);
            it.imageUrls.addAll(imgs);
            if (!imgs.isEmpty()) it.imageUrl = imgs.get(0);
            list.add(it);
        }
        return list;
    }

    /** 固定的匿名设备标识：SharedPreferences 持久化，重启不变，让服务端形成弱画像 */
    private static String cuid = "";
    public static void initCuid(android.content.Context ctx) {
        android.content.SharedPreferences sp = ctx.getSharedPreferences("tieba_device", 0);
        cuid = sp.getString("cuid", "");
        if (cuid.isEmpty()) {
            cuid = "wappc_" + java.util.UUID.randomUUID().toString().replace("-", "");
            sp.edit().putString("cuid", cuid).apply();
        }
    }
    public static String getCuid() { return cuid.isEmpty() ? "wappc_anonymous" : cuid; }

    /** 10. 首页推荐流（Web 兜底：offset 分页，实测只有 offset 生效） */
    public static List<ThreadItem> getFeedList(int offset) throws Exception {
        Map<String, String> p = new LinkedHashMap<>();
        p.put("is_new", "1"); p.put("tag_id", "like"); p.put("offset", String.valueOf(offset));
        // 加时间戳绕开服务端/CDN 缓存，模拟平台"每次进都刷新"
        p.put("_", String.valueOf(System.currentTimeMillis()));
        String text = request(BASE + "/f/index/feedlist", p, false);
        // 返回是 JSON：{"no":0,"data":{"html":"<li...>"}}，必须先取出 data.html
        String html;
        try {
            JSONObject j = new JSONObject(text);
            html = j.optJSONObject("data").optString("html", "");
        } catch (Exception e) {
            html = text; // 兜底：万一直接返回 HTML
        }
        List<ThreadItem> list = new ArrayList<>();
        if (html.isEmpty()) return list;
        Pattern li = Pattern.compile("<li[^>]*data-thread-id=\"(\\d+)\"[^>]*>(.*?)</li>", Pattern.DOTALL);
        // 实际结构：<a ... class="title feed-item-link" title="标题" ...>
        Pattern titlePat = Pattern.compile("class=\"title feed-item-link\"[^>]*title=\"([^\"]*)\"");
        Pattern forumPat = Pattern.compile("class=\"n_name feed-forum-link\"[^>]*title=\"([^\"]*)\"");
        Matcher m = li.matcher(html);
        while (m.find()) {
            ThreadItem it = new ThreadItem();
            it.tid = m.group(1);
            String block = m.group(2);
            Matcher tm = titlePat.matcher(block);
            if (tm.find()) it.title = tm.group(1);
            Matcher fm = forumPat.matcher(block);
            if (fm.find()) it.forum = fm.group(1);
            it.summary = block.replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").trim();
            if (it.summary.length() > 100) it.summary = it.summary.substring(0, 100);
            list.add(it);
        }
        return list;
    }

    /** 11. 推荐吧/签到状态信息 */
    public static JSONObject getForumRecommend() throws Exception {
        Map<String, String> d = base();
        signPc(d);
        return new JSONObject(request(BASE + "/c/f/forum/forumrecommend", d, true));
    }

    /** 吧信息（复用 frs 接口返回的 forum 字段，无需额外请求） */
    public static ForumInfo getForumInfo(String kw) throws Exception {
        Map<String, String> d = base();
        d.put("kw", kw); d.put("pn", "1");
        d.put("is_good", "0"); d.put("cid", ""); d.put("sort_type", "-1");
        d.put("is_newfrs", "1"); d.put("is_newfeed", "1");
        d.put("rn", "1"); d.put("rn_need", "1"); d.put("tbs", "");
        signPc(d);
        JSONObject j = new JSONObject(request(BASE + "/c/f/frs/page_pc", d, true));
        checkError(j);
        JSONObject f = j.optJSONObject("forum");
        if (f == null) throw new IOException("未找到吧信息");
        ForumInfo fi = new ForumInfo();
        fi.name = f.optString("name", "");
        fi.id = f.optString("id", "");
        fi.slogan = f.optString("slogan", "");
        fi.firstClass = f.optString("first_class", "");
        fi.secondClass = f.optString("second_class", "");
        fi.memberNum = f.optString("member_num", "");
        fi.postNum = f.optString("post_num", "");
        fi.threadNum = f.optString("thread_num", "");
        fi.avatar = f.optString("avatar", "");
        JSONArray mgr = f.optJSONArray("managers");
        if (mgr != null) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < mgr.length(); i++) {
                JSONObject x = mgr.optJSONObject(i);
                if (x == null) continue;
                if (sb.length() > 0) sb.append("、");
                sb.append(x.optString("show_name", x.optString("name", "")));
            }
            fi.managers = sb.toString();
        }
        JSONArray gc = f.optJSONArray("good_classify");
        if (gc != null) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < gc.length(); i++) {
                JSONObject x = gc.optJSONObject(i);
                if (x == null) continue;
                String cname = x.optString("class_name", "");
                if (sb.length() > 0) sb.append(" / ");
                sb.append(cname);
                fi.classNames.add(cname);
                fi.classIds.add(x.optString("class_id", "0"));
            }
            fi.goodClasses = sb.toString();
        }
        return fi;
    }

    /** 12. 匿名 tbs token（HTTPS 会 301 跳 HTTP，直接用 HTTP 避免跨协议重定向失败） */
    public static String getTbs() throws Exception {
        String text = request("http://tieba.baidu.com/dc/common/tbs",
                new LinkedHashMap<String, String>(), false);
        return new JSONObject(text).optString("tbs", "");
    }
}
