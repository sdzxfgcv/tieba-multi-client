# 贴吧免登录 API 全量清单与择优结论（2026-11-27 沙箱实测）

## 说明
- "择优"定义：同一功能有多个候选接口时只选实测最稳的一个；不同功能接口全部保留。
- 实测环境：沙箱 Linux，Python requests，无 BDUSS/Cookie。
- 失效判定：403 安全验证 / error_code != 0 / 返回空。

## 按功能分组的最终选择

| # | 功能 | 采用接口 | 签名 | 实测 |
|---|---|---|---|---|
| 1 | 吧内帖子列表 | `POST /c/f/frs/page_pc` | PC | ✅ 200, 31 条 |
| 2 | 帖子详情楼层 | `POST /c/f/pb/page_pc` | PC | ✅ 200, 7+ 楼 |
| 3 | 全吧搜索 | `POST /c/s/searchpost` | PC | ✅ 200, 30 条 |
| 4 | 贴吧目录 | `GET /mo/q/common/getAllForumDir` | 无 | ✅ 200 |
| 5 | 关键词联想 | `GET /suggestion` | 无 | ✅ 200 |
| 6 | 热门话题榜 | `POST /c/f/recommend/topicList` | PC | ✅ 200, 30 条 |
| 7 | 用户资料 | `POST /c/u/user/profile` (c.tieba.baidu.com, App salt 大写) | APP | ✅ 200, 31KB |
| 8 | 用户发帖 | `POST /c/u/feed/userpost` | APP | ✅ 200 (需正确 uid) |
| 9 | 楼中楼 | `POST /c/f/pb/floor` | APP | ✅ 200, 14KB |
| 10 | 首页推荐流 | `GET /f/index/feedlist` | 无 | ✅ 200 (HTML 片段) |
| 11 | 推荐吧/签到状态 | `POST /c/f/forum/forumrecommend` | PC | ✅ 200 |
| 12 | 图片 CDN | `GET tiebapic.baidu.com/forum/pic/item/...` | 无 | ✅ 200 image/jpeg |

## 同功能候选的择优理由

### 帖子列表（候选 5 个）
- A1 App protobuf `cmd=301001`：字段最全但需构造 protobuf 二进制，App 内实现复杂 → 弃
- A2 App form `/c/f/frs/page`：可用但字段少 → 弃
- **A3 PC `/c/f/frs/page_pc`：JSON 结构清晰、免 Cookie、实测最稳 → 选**
- A5 Web `/f?kw=`：403 风控 → 弃
- A7 protobuf `cmd=309622` tab 列表：功能重叠，暂不做

### 帖子详情（候选 4 个）
- **B3 PC `/c/f/pb/page_pc`：JSON、免 Cookie、实测 7 楼 → 选**
- B1 protobuf `cmd=302001`：复杂 → 弃
- B2 App form `/c/f/pb/page`：字段少 → 弃
- B4 Web `/p/{tid}`：403 → 弃

### 搜索（候选 3 个）
- **D1 PC `/c/s/searchpost`：POST form、PC salt、实测 30 条 → 选**
- D2 App form 同名接口：可用但需 App 设备参数 → 弃
- D3 H5 `/mo/q/search/thread`：GET、200 但字段杂 → 弃

### 用户资料（候选 4 个）
- **I3 `/c/u/user/profile` App salt：实测 31KB 完整数据 → 选**
- I4 `/home/get/panel`：实测可用但字段少（仅简介） → 保留为补充
- I6 `/c/u/pc/userCard`：error_code 210009 → 弃

### 首页推荐（候选 2 个）
- F1 `/c/f/excellent/personalized`：300000 错误 → 弃
- **F3 `/f/index/feedlist`：200 HTML 片段可解析 → 选**

### 热榜（候选 3 个）
- **G1 `/c/f/recommend/topicList`：实测 30 条完整数据 → 选**
- G2 `/mo/q/hotMessage/list`：返回空 → 弃
- G7 Web hottopic HTML：200 但解析复杂 → 弃

### 吧资料（候选 3 个）
- E1 `/c/f/frs/frsBottom`：110001 → 弃
- E2 `/c/f/forum/getforumdetail`：300000 → 弃
- **E4 frs 接口自带 `forum` 字段（fid/member_num/头像等）→ 从帖子列表接口取，无需单独请求**

## 失效/不可用清单

| 接口 | 原因 |
|---|---|
| `/f?kw=`、`/f/search/res`、`/p/totalComment`、`/sign/index`、`/sign/info` | 403 百度安全验证 |
| `/c/f/frs/frsBottom` | error_code 110001 |
| `/c/f/forum/getforumdetail` | error_code 300000 |
| `/c/f/excellent/personalized` | error_code 300000 |
| `/mo/q/hotMessage/list` | 返回空 |
| `/c/u/pc/userCard`、`/c/u/feed/myThread` | error_code 210009 |

## 2026-12-02 补充（FluxTie 域名与详情兜底）

- 有设备 DNS 把 `tieba.baidu.com` 解析到不可达 IP（`14.215.182.28:443`），同一接口换 `c.tieba.baidu.com` 可通。网络层改为按 `https://c.tieba.baidu.com` → `http://c.tieba.baidu.com` → `https://tieba.baidu.com` → `http://tieba.baidu.com` 自动切换，签名只依赖参数与路径，换域名无需重签。
- FluxTie `MiniTiebaApi` 同款 APP 详情接口 `POST c.tieba.baidu.com/c/f/pb/page`（APP salt + 固定 cuid）实测 `error_code=0`、`post_list` 从第 1 楼开始且 `type=3` 图片字段齐全，作为 PC `/c/f/pb/page_pc` 失败时的兜底数据源。
- 旧结论「`/c/f/excellent/personalized` 300000 弃用」已被后续实测推翻：POST 版带固定 cuid 匿名可用，首页推荐已采用该接口。
- 浏览历史列表本身不联网；点开历史帖子时若 PC 接口失败且无本地缓存，会显示历史中持久化的首图/摘要离线预览，不再抛原始连接异常。
