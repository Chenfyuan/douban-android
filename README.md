<div align="center">

# 清瓣 · Qingban

**匿名只读的豆瓣 Android 客户端，基于 Kotlin 与 Jetpack Compose 构建。**

[![CI](https://github.com/Chenfyuan/douban-android/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/Chenfyuan/douban-android/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/Chenfyuan/douban-android?label=release&sort=semver)](https://github.com/Chenfyuan/douban-android/releases/latest)
[![Stars](https://img.shields.io/github/stars/Chenfyuan/douban-android?style=flat)](https://github.com/Chenfyuan/douban-android/stargazers)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4.21-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-2026.09-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![Material 3](https://img.shields.io/badge/Material%203-Dynamic%20Color-3B6939)](https://m3.material.io/)
[![Android](https://img.shields.io/badge/Android-8.0%2B%20%28API%2026%29-3DDC84?logo=android&logoColor=white)](#构建与运行)

[项目简介](#项目简介) · [核心特性](#核心特性) · [技术栈与架构设计](#技术栈与架构设计) · [下载安装](#下载安装) · [构建与运行](#构建与运行) · [版本演进](#版本演进与后续计划) · [隐私与免责声明](#隐私与免责声明)

</div>

## 项目简介

清瓣把豆瓣上的电影、剧集、图书、音乐、豆列和小组讨论集中到一个原生 Android 应用中。浏览内容无需登录；想看、看过、收藏和追剧进度全部保存在本机。

应用不接入广告、开屏推广、统计分析或远程崩溃上报 SDK，界面主体由 Compose 原生绘制，长评和帖子正文也转换为原生段落呈现。网络层统一限流，已浏览的详情和评论可以离线重读。v1.3.0 的 Release APK 大小为 2,175,442 字节（约 2.1 MiB）。

当前文档对应 **v1.3.0**（`main` 分支最新提交）。

## 核心特性

### 浏览与发现

| 模块 | 内容 |
| --- | --- |
| 电影 | 热门榜、正在热映、即将上映、Top 250、实时热门 |
| 剧集 | 热门剧集 |
| 图书 | 畅销、热门、Top 250、高分、虚构、非虚构 |
| 音乐 | 热门新唱片、华语新碟 |
| 标签发现 | 按影视、图书、音乐分类浏览，支持默认、热度、评分、时间四种排序；详情页标签可直接进入 |
| 每日一部 | 按日期从「想看」中选取一部，没有想看记录时从热门影片中选取，同一天内保持不变 |
| 搜索 | 分影视、图书、音乐、小组检索；保存最近 20 条搜索记录，自动去重，可单条删除或全部清空 |

### 详情与社区

- **条目详情**：评分、简介、标签、相关推荐及收录该条目的豆列。图书详情包含作者简介和目录；音乐详情包含表演者、发行信息与曲目列表；影视详情提供完整演职员表。
- **影人页面**：查看影人资料、作品和照片，作品可按默认顺序、评分或年份排序。
- **图片浏览**：左右切换剧照与海报，支持双指缩放、双击放大，并可保存到系统相册。
- **短评与长评**：短评可切换热门或最新；长评有独立阅读页，支持小、中、大三档字号、顶部阅读进度条和剧透提示。
- **豆列与讨论**：浏览豆列中的书影音条目，阅读影视条目下的讨论话题。
- **小组**：搜索并收藏小组，话题可按默认、热门、最新排列，查看帖子正文及回应。

### 个人记录与追剧

- **想看与看过**：标记想看或看过，看过时可附上一句话短评；移除或切换状态支持 Snackbar 撤销。
- **收藏与历史**：收藏条目（含评分与类型）、长评和小组，自动记录浏览历史，支持单条或清空撤销。
- **本地备份与恢复**：支持将想看、看过、短评、收藏、历史与追剧进度导出为 JSON 或从备份文件导入合并，并对异常损坏数据自动保留备份。
- **追剧进度**：记录剧集看到第几集，并显示与总集数对应的进度。
- **年度回顾**：根据看过记录统计全年数量、按月分布、类型分布和豆瓣评分分布，可生成分享卡片。
- **上映提醒**：可选功能，默认关闭。开启后由 WorkManager 每天在联网时检查一次，「想看」中的电影或剧集将在当天或之后 3 天内上映时发送本地通知，同一上映日只提醒一次。

### 缓存与网络

- **离线缓存**：条目详情、短评、长评、影人、豆列、小组及帖子等内容采用 cache-first 策略，命中缓存时不发起网络请求；手动刷新会重新获取，刷新遇到网络错误时回退到已有缓存。最多保存 300 条、总计 8 MB，超出后按最近最少使用（LRU）淘汰，可在设置中一键清空。
- **内存缓存与图片缓存**：搜索和榜单仅使用 10 分钟有效的内存缓存（最多 120 条），不写入上述离线缓存。图片由 Coil 独立缓存，磁盘上限为 200 MB。
- **分块加载**：详情页先用列表中已有的信息渲染，再加载详情和其他模块；附属模块加载失败时可单独重试。
- **请求控制**：所有数据接口请求共用一个限流器，任意两次请求的发起间隔不少于 1 秒。遇到 400、403、429 等响应时显示中文提示，不自动重试。

### 界面与交互

- **Material 3**：支持跟随系统、浅色和深色主题。Android 12 及以上可启用 Material You 动态取色，其他情况使用内置的低饱和豆绿色配色。
- **液态玻璃底栏**：基于 [AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass) 实现悬浮底栏，支持拖动交互；Android 12 以下使用半透明胶囊样式。
- **返回手势**：支持 Android 预测性返回，手势过程中可预览上一页，取消手势后恢复当前页。
- **外部链接**：可打开豆瓣电影、剧集、图书、长评、豆列、影人和小组链接，也能接收其他应用分享过来的文本并从中提取豆瓣链接。
- **分享卡片**：在本地绘制包含海报、评分和一句话推荐的图片，通过系统分享菜单发送或保存。
- **本地诊断**：保留最近 20 条崩溃日志，可复制或清空，不会自动上传。

## 技术栈与架构设计

| 领域 | 技术 | 版本 / 用途 |
| --- | --- | --- |
| 语言与界面 | Kotlin、Jetpack Compose、Material 3 | Kotlin 2.4.21；Compose BOM 2026.09.00 |
| 构建 | Android Gradle Plugin、Gradle Wrapper | AGP 9.4.1；Gradle 9.8.1 |
| AndroidX | Activity Compose、Core KTX、Core SplashScreen、Lifecycle Runtime Compose | Activity 1.13.0；Core 1.19.1；SplashScreen 1.2.0；Lifecycle 2.11.0 |
| 网络 | OkHttp、org.json | OkHttp 4.12.0；匿名 GET 请求与 JSON 解析 |
| 图片 | Coil 3 | 3.3.0，使用 OkHttp 加载图片 |
| 富文本 | jsoup | 1.21.2，将长评和帖子 HTML 转换为原生段落 |
| 视觉效果 | Backdrop、Shapes | 2.0.1、1.2.1，液态玻璃底栏 |
| 本地存储与后台任务 | SharedPreferences、文件系统、WorkManager | WorkManager 2.10.1，负责上映提醒 |
| 测试 | JUnit 4、Robolectric、AndroidX Test | JUnit 4.13.2；Robolectric 4.16 |

### 架构要点

- **单模块结构**。工程只包含 `app` 模块，代码分为 `data` 和 `ui` 两部分。`App` 在启动时创建全局的网络与本地存储实例，不使用依赖注入框架。
- **自定义导航与状态管理**。页面路由由密封接口 `Route` 定义，`Navigator` 维护 Compose 可观察的页面栈。每个页面条目持有自己的状态和协程作用域，页面弹出时取消对应协程。通用的 `Loadable` 管理单个数据块的加载状态，`Paged` 按偏移量处理分页。
- **数据接口适配**。`DoubanApi` 访问豆瓣手机网页使用的 `rexxar/api/v2` 接口，不携带账号凭据，也不使用官方客户端的 API Key。网络请求函数可在测试中替换，便于验证缓存命中和失败回退。
- **构建优化与启动稳定性**。Release 构建启用 R8 代码压缩、混淆和资源缩减，并移除 verbose、debug、info 级别的日志调用。ProGuard 规则保留 Room 数据库和 WorkManager Worker 通过反射调用的构造函数；只有用户开启上映提醒时，应用启动流程才会访问 WorkManager。
- **自动化测试**。现有 60 个单元测试，覆盖数据解析、深链路由（含音乐）、页面栈序列化恢复、缓存原子写入与首页离线兜底、JSON 导入导出与损坏保护、搜索历史，以及携带旧版本数据冷启动、从通知或深链启动等场景。

### 目录结构

```text
app/src/main/java/com/tavi/douban/
├── App.kt                  # Application，全局实例与图片加载配置
├── MainActivity.kt         # 唯一的 Activity，处理外部链接与分享
├── CrashLog.kt             # 本地崩溃日志
├── ReleaseReminder.kt      # WorkManager 上映提醒
├── data/
│   ├── DoubanApi.kt        # 豆瓣接口、限流与内存缓存
│   ├── Models.kt           # 数据模型
│   ├── Parser.kt           # JSON 解析
│   ├── OfflineCache.kt     # 磁盘离线缓存与搜索历史
│   ├── Prefs.kt            # SharedPreferences 中的个人记录与设置
│   ├── Recap.kt            # 年度回顾统计
│   ├── Release.kt          # 上映日期解析
│   ├── Stats.kt            # 本地使用统计与每日一部
│   └── WorksSort.kt        # 影人作品排序
└── ui/
    ├── Nav.kt              # 路由、页面状态与深链解析
    ├── RouteCodec.kt       # 页面栈序列化与配置变更恢复
    ├── PredictiveNav.kt    # 纯横向跟手预测性返回与页面状态保持
    ├── Theme.kt            # 主题与动态取色
    ├── Common.kt           # 通用界面组件
    ├── HomeScreen.kt       # 首页榜单
    ├── SubjectScreens.kt   # 条目、影人与长评页面
    ├── Gallery.kt          # 图片保存到相册
    ├── GroupScreens.kt     # 小组与帖子
    ├── LibraryScreens.kt   # 个人记录与短评列表
    ├── OtherScreens.kt     # 搜索、设置、看图与标签发现
    ├── V3Screens.kt        # 豆列、看过、每日卡片与使用统计
    ├── V4Screens.kt        # 年度回顾、提醒开关与崩溃日志界面
    ├── Html.kt             # 富文本解析与排版
    ├── ShareCard.kt        # 分享卡片
    ├── Glass.kt            # 液态玻璃底栏
    └── glass/              # 底栏拖动与高光交互
```

单元测试位于 `app/src/test/`，其中 `resources/samples/` 保存了用于解析测试的接口响应样例。

## 下载安装

正式版安装包由 GitHub Actions 在推送 `v*` 标签时自动构建、签名并发布，可在 [Releases](https://github.com/Chenfyuan/douban-android/releases) 页面下载：

- `qingban-<版本号>.apk`：签名 Release 安装包，适用于 Android 8.0（API 26）及以上。
- `SHA256SUMS`：安装包的 SHA-256 校验值，下载后可执行 `sha256sum -c SHA256SUMS` 核对文件完整性。

每个发布包在构建时都会先通过全部单元测试，发布前再经 `apksigner` 验签，并用 `dexdump` 确认 R8 混淆后 WorkManager 相关的关键构造函数仍然保留。

## 构建与运行

### 环境要求

| 项目 | 要求 |
| --- | --- |
| JDK | 17 |
| Android SDK | Android SDK Platform 37（`compileSdk = 37`） |
| 最低运行版本 | Android 8.0（`minSdk = 26`） |
| 目标版本 | `targetSdk = 37` |
| Gradle | 使用仓库自带的 Gradle Wrapper（Gradle 9.8.1） |

### 构建命令

```bash
git clone https://github.com/Chenfyuan/douban-android.git
cd douban-android

# 配置 Android SDK 路径（该文件已被 Git 忽略）
echo "sdk.dir=/path/to/Android/Sdk" > local.properties

# 调试包
./gradlew assembleDebug

# 单元测试
./gradlew testDebugUnitTest

# Release 包
./gradlew assembleRelease
```

也可以用 Android Studio 直接打开项目目录。构建产物位于 `app/build/outputs/apk/`：

- 调试包：`app/build/outputs/apk/debug/app-debug.apk`
- Release 包：`app/build/outputs/apk/release/`

### Release 签名

签名文件和签名配置不存放在本仓库中。构建签名的 Release 包时，在仓库外创建一个 properties 文件，包含 `storeFile`、`storePassword`、`keyAlias` 和 `keyPassword`，然后通过环境变量指定该文件：

```bash
DOUBAN_SIGNING_PROPERTIES=/path/to/signing.properties ./gradlew assembleRelease
```

未设置该环境变量时，生成的 Release 包不会被签名。

### 持续集成与自动发版

仓库通过 GitHub Actions 完成持续集成与发版：

| 工作流 | 触发条件 | 主要步骤 |
| --- | --- | --- |
| [CI](.github/workflows/ci.yml) | 推送到 `main`、Pull Request、手动触发 | 运行全部单元测试（含 Robolectric 冷启动测试），构建调试包与未签名 Release 包，并用 `dexdump` 校验 R8 混淆后的关键构造函数 |
| [Release](.github/workflows/release.yml) | 推送 `v*` 标签、手动指定已有标签 | 运行单元测试，使用仓库 Secrets 中的发布密钥签名构建 Release 包，验签并校验 R8 产物，然后创建 GitHub Release 并上传 `qingban-<版本号>.apk` 与 `SHA256SUMS` |

发布标签需与 `app/build.gradle.kts` 中的 `versionName` 一致。签名密钥与口令只保存在仓库 Secrets 中，构建时写入运行器的临时目录，任务结束后删除，不会进入仓库。CI 不读取签名密钥，来自 fork 的 Pull Request 也可以正常运行。

## 版本演进与后续计划

| 版本 | 主要变化 |
| --- | --- |
| [v1.0.0](https://github.com/Chenfyuan/douban-android/tree/v1.0.0) | 首个正式版。包含书影音浏览、搜索、豆列、每日一部、个人记录、小组、深链、分享卡片、预测性返回、年度回顾、上映提醒和本地崩溃日志 |
| [v1.1.0](https://github.com/Chenfyuan/douban-android/tree/v1.1.0) | 新增详情与评论的离线缓存、附属模块失败后的局部重试，以及最多 20 条的搜索历史 |
| [v1.2.0](https://github.com/Chenfyuan/douban-android/tree/v1.2.0) | 新增标签发现、影人作品排序、剧集进度、图片保存、条目讨论、图书多榜、音乐榜与音乐搜索 |
| v1.3.0 | 合入 1.2.1（标签按类型浏览、音乐元信息与曲目、页面栈恢复），并完成 P0 体验与可靠性升级：纯横向线性跟手预测性返回、跨页与子榜滚动位置保持、本地数据 JSON 导入导出与损坏保护、列表/状态变更 Snackbar 撤销、分享卡片分离相册写入与真实错误提示、音乐深链与收藏评分修复、深浅色状态栏同步、首页榜单磁盘离线缓存与原子写入、详情/帖子/上映提醒网络健壮性修复 |

后续计划：

- 将想看、看过、收藏和浏览历史整合到统一的个人库页面，增加筛选、排序与视图切换。
- 补齐「在看」状态、个人打分与图书阅读进度，以及详情页播放平台/获奖信息展示。
- 在 GitHub Actions CI 的基础上，补充更多界面与端到端测试。

## 隐私与免责声明

### 隐私

清瓣是匿名、只读、非商业性质的个人第三方客户端，不提供注册、登录、评论、发帖等需要账号的功能。需要登录才能查看的豆瓣内容，无法在清瓣中打开。

想看、看过、个人短评、收藏、浏览历史、搜索历史、追剧进度、使用统计和崩溃日志均保存在设备本地。清瓣自身不上传这些数据，也不包含任何统计埋点或遥测服务。应用会向豆瓣及其图片服务器请求内容和图片；通过系统分享功能发送内容时，由接收方应用处理。个人记录可在应用内删除，离线缓存可在设置中清空。

应用清单声明的权限如下：

- `INTERNET`：加载内容和图片。
- `POST_NOTIFICATIONS`：发送上映提醒，仅在开启提醒时申请（Android 13 及以上）。
- `WRITE_EXTERNAL_STORAGE`：在 Android 9 及以下保存图片到相册。

WorkManager 等依赖库还会在合并后的清单中加入网络状态、唤醒锁、开机广播和前台服务等权限；v1.2.0 安装包另包含 Android 9 及以下的 `READ_EXTERNAL_STORAGE` 权限。

### 免责声明

清瓣与豆瓣没有关联，也未获得豆瓣官方授权或认可。应用内的条目信息、图片、评分、评论和帖子等版权归豆瓣及相应权利人所有。

应用使用的是豆瓣手机网页（m.douban.com）自身调用的接口，并非豆瓣对外开放的 API，可能随时变更或停止服务。使用该接口不符合豆瓣用户协议。本项目仅供个人学习和交流，请勿用于商业用途或大规模抓取。如权利人有异议，请通过仓库的 Issue 联系处理。

## 致谢

- [AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass)：液态玻璃效果。`ui/glass/` 目录下的部分手势与交互代码改编自该项目的示例（Apache License 2.0）。
