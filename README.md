# 清瓣

一个**仅供个人自用**的第三方豆瓣 Android 客户端：无广告、无开屏、只读浏览。

> 数据来自豆瓣手机网页（m.douban.com）自己使用的 `rexxar/api/v2` JSON 接口，匿名访问，不登录。
> 不使用官方客户端的 apiKey / 签名，不冒充官方 App，不分析官方 APK。
> 这套接口并非豆瓣公开开放的 API，随时可能变化；使用它也不符合豆瓣用户协议。本项目不公开发布、不商用。

## 功能（v1.2.0）

### 1.2.0 新增
- 详情页「喜欢这部的人也喜欢」、标签可点进标签发现（热度/评分/时间）
- 影人作品本地按评分/年份排序；剧集本地「看到第几集」（仅总集数）
- 剧照/海报保存到相册；条目讨论只读列表
- 图书多榜（畅销/热门/Top250/高分/虚构/非虚构）、音乐榜（热门新唱片/华语新碟）与音乐搜索



- 首页：电影热门榜 / 正在热映 / 即将上映 / 实时热门；热门剧集；图书畅销榜（液态玻璃悬浮底栏）
- 搜索：影视 / 图书 / 小组
- 书影音详情：评分、简介、标签、剧照、短评、长评、相关推荐
- 完整演职员表与影人页（资料、作品、照片）
- 长评独立阅读页：字号大中小、顶部进度条、跟随深色
- 分享卡片：海报 + 评分 + 一句话 + 「来清瓣，没广告也能看豆瓣」
- 本地：浏览历史、想看清单、收藏（条目 / 长评 / 小组）
- 小组：话题、帖子、回应
- 分页加载；Material 3、动态取色、深色模式、预测性返回

## 对豆瓣服务器的克制

- 全局限速：任意两次接口请求间隔 ≥ 1 秒
- 内存 + 磁盘缓存 10 分钟；网络失败时回退到旧缓存
- 详情页先拉关键信息再排队加载其余块
- 400 / 403 / 429 等错误给出中文提示，不自动重试轰炸

## 构建

```bash
./gradlew :app:testDebugUnitTest
DOUBAN_SIGNING_PROPERTIES=/path/to/signing.properties ./gradlew :app:assembleRelease
```

签名 properties（storeFile / storePassword / keyAlias / keyPassword）放在仓库外，不提交。

技术栈：Kotlin、Jetpack Compose、Material 3、OkHttp、Coil 3、jsoup、[Kyant0/backdrop](https://github.com/Kyant0/AndroidLiquidGlass)。
