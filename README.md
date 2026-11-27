# 贴吧浏览 TiebaMultiClient

免登录、免 BDUSS 的第三方贴吧 Android 客户端，基于实测可用的 PC 端签名 JSON API。

## 功能

- 进吧浏览：输入吧名 → 帖子列表（标题/作者/摘要/回复数/时间）
- 帖子详情：楼层列表（作者、时间、正文、图片链接标记）
- 全吧搜索：关键词搜索帖子
- 贴吧目录：H5 接口获取全部分类与贴吧名
- 全部接口免登录（无需 BDUSS/Cookie）

## API 来源（择优）

| 功能 | 接口 | 签名 |
|---|---|---|
| 帖子列表 | `POST tieba.baidu.com/c/f/frs/page_pc` | PC_SALT = `36770b1f34c9bbf2e7d1a99d2b82fa9e` |
| 帖子详情 | `POST tieba.baidu.com/c/f/pb/page_pc` | 同上 |
| 搜索 | `POST tieba.baidu.com/c/s/searchpost` | 同上 |
| 贴吧目录 | `GET tieba.baidu.com/mo/q/common/getAllForumDir` | 无 |

签名算法：参数按 key 升序拼 `k=v`（无 `&`）+ PC 盐 → MD5 小写 hex → `sign`。
网页 HTML 版 `/f?kw=` 会被风控 403，故不用；JSON 接口实测 200 可用。

## 构建

GitHub Actions `workflow_dispatch` 或 push main 触发，产物 `TiebaMultiClient.apk`。
