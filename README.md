# 左程云专属 · B 站纯净刷课 App

## 项目阶段与迭代说明（2026-12-31）

当前处于**实施阶段**：已有完整 Kotlin/Compose 工程、B 站 WBI 签名与 Retrofit 网络层、字幕解析、DataStore 设置、GitHub Actions 云端出包流程，以及 `preview/index.html` 的 UI 预览；仍在真机调试与功能打磨中，尚未正式发布。本仓库会持续提交迭代，README 与代码以最新提交为准。

**本人角色**：个人发起并定义需求（无推荐信息流、专注单一 UP 主、自动配 AI 字幕、倍速与续播），AI 辅助实现主要代码，本人负责调试、构建验证、交付后自检与迭代决策。

**待优化方向**：真机播放与字幕渲染验证、倍速/续播与列表卡片进度条打磨、离线与缓存策略、清晰度与风控兜底。

> 想快速看界面：直接打开 `preview/index.html`；想出包：Android Studio 本地 Run，或仓库 Actions 里跑 `Build LeftYun APK`。

---

一个**只有左程云**视频的 Android 播放器。没有首页推荐、没有信息流、没有让你分心的东西——
进来就是左程云的视频列表，点开就播，有 AI 字幕（或普通字幕）就自动带上字幕。

## ✨ 功能

- **只有左程云**：通过 UP 主空间接口（`x/space/wbi/arc/search`）拉取，首页零推荐、零信息流。
- **搜索仍在左程云范围内**：顶部搜索框只在当前 UP 主视频里搜，不会把你带去别的地方。
- **自动字幕**：优先挂载 B 站 **AI 字幕**，没有 AI 字幕时回退到中文/普通字幕；字幕实时渲染在画面上。
- **清晰度可选**：设置里选 360P / 480P / 720P / 1080P / 1080P+（填了 SESSDATA 才能解锁高清）。
- **可换 UP 主**：设置里改 UID 即可（左程云默认 `8888480`；马士兵官方号里的左程云是 `1899706498`）。
- **原生安卓**：Kotlin + Jetpack Compose + ExoPlayer，安装包小、启动快。

## 📦 两种出包方式

### 方式一：本地 Android Studio 编译（推荐，自己改代码最方便）

1. 安装 [Android Studio](https://developer.android.com/studio)（最新版即可，会自动装好 SDK）。
2. 打开本项目根目录 `LeftYunPlayer/`（File → Open）。
3. 连上手机（开发者选项里打开「USB 调试」），或新建一个模拟器。
4. 点右上角 ▶ Run，选你的设备，等它装好自动打开即可。
   - 想直接拿 APK：菜单 Build → Build Bundle(s) / APK → Build APK(s)，产物在
     `app/build/outputs/apk/debug/app-debug.apk`。
5. 手机首次安装需允许「未知来源」安装。

> 本地调试版包名带 `.debug` 后缀（`com.leftyun.player.debug`），和正式版可共存。

### 方式二：GitHub Actions 云端自动出包（不用装 Android Studio）

1. 把这个仓库推到你的 GitHub。
2. 仓库页面 → **Actions** → 找到 `Build LeftYun APK` → **Run workflow**（或随便 push 一次到 main/master 也会自动触发）。
3. 跑完后在对应的 workflow run 里下载 **Artifact** `leftyun-player-apk`，里面就是 `app-debug.apk`。
4. 把 APK 传到手机安装即可。

> 云端出的是 debug 包，免费、无需任何密钥，适合不想配环境的人。

## 🔑 关于 SESSDATA（可选，但建议填）

SESSDATA 是 B 站登录态。不填也能看（默认 1080P 以下），**填了能解锁更高清晰度**。

获取方式：
1. 电脑浏览器登录 [bilibili.com](https://www.bilibili.com)。
2. 打开开发者工具（F12）→ Application（应用）→ Cookies → `https://www.bilibili.com`。
3. 找到名为 `SESSDATA` 的那条，复制它的值（一串很长的字符）。
4. App 内点右上角 ⚙ 设置 → 粘贴到「B 站 SESSDATA」→ 保存。

> 安全提示：SESSDATA 只存在你手机本地（DataStore），不会上传到任何服务器。

## 🎯 切换 UP 主（改 UID）

设置里「UP 主 UID」默认是左程云 `8888480`。
想看马士兵官方账号里左程云的视频，改成 `1899706498` 保存即可。

## ⚠️ 注意事项

- **需要联网**：视频和字幕都实时从 B 站拉，App 不内置任何缓存库（想离线看可后续加）。
- **B 站风控**：账号被风控时高清可能拉不到，降低清晰度或稍后再试即可；普通观看不受影响。
- **字幕来源**：依赖 B 站 `x/player/v2` 接口返回的字幕；某些老视频没有字幕时就不会显示，属正常。
- **WBI 签名**：所有列表/播放接口都走了官方 WBI 签名，签名 key 10 分钟刷新一次，无需手动维护。

## 🗂 项目结构

```
LeftYunPlayer/
├─ app/src/main/java/com/leftyun/player/
│  ├─ MainActivity.kt            # 入口 + Compose 导航
│  ├─ data/
│  │  ├─ models.kt                # 所有 Gson 数据类
│  │  ├─ WbiSigner.kt             # B 站 WBI 签名（关键）
│  │  ├─ BilibiliApi.kt           # Retrofit 接口
│  │  ├─ RetrofitClient.kt        # 网络层 + AuthState(SESSDATA)
│  │  ├─ SubtitleParser.kt        # 字幕 json → WebVTT
│  │  └─ SettingsRepository.kt    # DataStore 设置
│  └─ ui/
│     ├─ ViewModels.kt            # 列表 / 播放 ViewModel
│     ├─ VideoListScreen.kt       # 列表页
│     └─ PlayerScreen.kt          # 播放页
├─ .github/workflows/build-apk.yml  # 云端出包
└─ README.md
```

---
想先看看长啥样？打开 `preview/index.html`（或联系我发你在线预览）即可在浏览器里体验 UI，无需装任何东西。
