# 贴吧浏览 TiebaMultiClient

免登录、免 BDUSS 的第三方贴吧 Android 客户端，覆盖实测可用的全部匿名 API。

## 功能（12 类 API）

**主页**：进吧（帖子列表）、搜索、贴吧目录、**更多**（跳转扩展页）

**更多页**：
- 热榜话题（30 条实时话题榜）
- 首页推荐流（HTML 片段解析）
- 关键词联想（吧名/成员数）
- 用户资料（昵称/性别/发帖/获赞/粉丝等）
- 用户发帖
- 推荐吧信息
- 匿名 tbs token

**帖子详情**：楼层列表，点击楼层查看楼中楼回复

## API 清单与择优

完整清单见仓库 `docs/` 或项目根目录 `API_SELECTION.md`。

| 功能 | 采用接口 | 签名 |
|---|---|---|
| 帖子列表 | `POST /c/f/frs/page_pc` | PC |
| 帖子详情 | `POST /c/f/pb/page_pc` | PC |
| 全吧搜索 | `POST /c/s/searchpost` | PC |
| 贴吧目录 | `GET /mo/q/common/getAllForumDir` | 无 |
| 关键词联想 | `GET /suggestion` | 无 |
| 热门话题榜 | `POST /c/f/recommend/topicList` | PC |
| 用户资料 | `POST c.tieba.baidu.com/c/u/user/profile` | APP |
| 用户发帖 | `POST c.tieba.baidu.com/c/u/feed/userpost` | APP |
| 楼中楼 | `POST c.tieba.baidu.com/c/f/pb/floor` | APP |
| 首页推荐 | `GET /f/index/feedlist` | 无 |
| 推荐吧 | `POST /c/f/forum/forumrecommend` | PC |
| 匿名 tbs | `GET /dc/common/tbs` | 无 |

签名：参数按 key 升序拼 `k=v`（无 `&`，空值参与）+ salt → MD5。
- PC salt: `36770b1f34c9bbf2e7d1a99d2b82fa9e`（小写 hex）
- APP salt: `tiebaclient!!!`（大写 hex）

择优原则：同一功能多个候选接口选实测最稳的；不同功能接口全部保留。
网页 HTML `/f?kw=` 等触发 403 风控，已弃用。

## 构建

GitHub Actions push main 或 `workflow_dispatch` 触发，产物 `TiebaMultiClient.apk`。
