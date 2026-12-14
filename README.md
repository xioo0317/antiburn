# 防烧屏 · Antiburn

LSPosed / Xposed 模块，包名 `com.android.antiburn`。给 OLED 屏做常驻防烧屏：像素位移、状态栏与导航栏兜底、应用内固定区域遮盖，并对抖音 / 红果短剧 / 快手 / B 站的常驻 UI 做分区隐藏。

> **本仓库只做反馈区。** 这里只有源码和 issue：**没有任何 Release、没有 APK、也没有带 APK 的压缩包。**
> 需要安装或更新，请走 LSPosed 平台 / 镜像仓库（见下）。主仓库只跟进代码与反馈，不再分发安装包。

## 反馈

- **App 内反馈**：`功能设置 › 反馈问题`，一句话描述，自动带机型 / 系统版本 / 模块版本与最近日志（v3.4.1 起）
- **问题反馈、功能建议**：也可以直接开 issue 👉 https://github.com/wumisc/antiburn/issues
- 开 issue 请附：机型、ROM 版本、Android 版本、LSPosed 版本、模块版本号，以及「诊断日志」导出（App 首页 › 功能设置 › 诊断日志 › 导出）。有日志和没日志，定位速度差一个数量级。
- 这里是**主仓库、也是唯一的反馈区**：issue 在这里收，源码在这里跟进；不建 Release、不挂 APK。
- **发布与更新**在 `Xposed-Modules-Repo/io.github.wumisc.antiburn`：LSPosed 平台从那里读取 Releases 分发新版本，安装包只在那里出。那个仓库的 issues 被平台统一禁用，请不要在那里留言（写了没人能看到）。

## 安装

1. LSPosed 里启用模块，作用域勾选 **系统框架（com.android.systemui）**；要让 App 内隐藏生效，再勾选目标视频 App。
2. 安装包用独立正式签名（`CN=Antiburn, O=wumisc, OU=Release, C=CN`）。**3.4.0 起签名与 3.3.x 不同**，覆盖安装会失败，请先卸载旧版再装。
3. 像素位移 / 遮盖按首页提示开对应开关；无障碍兜底通道可选。

## 目录

```
antiburn-lite/   模块源码（Android，Java + 少量 Compose/Kotlin）
tests/           本地验证套件（javac 直跑，不需要模拟器）
cf/              日志上传后端（Cloudflare Pages Functions + D1）
docs/            版本说明与设计记录
```

## 版本

当前源码版本 `3.9.3`（vc235）。v3.9.0 起采用 Coui（ColorOS）/ Miuix（MIUI）双 UI 架构，
可在「设置 › 主题设置」切换；v3.9.2 按 KSU v3.3.2 重写 Miuix 侧（每页独立玻璃顶栏、NavDisplay 路由与滑动返回、照搬取色设置页与玻璃菜单），
默认 UI 改为 Miuix（澎湃 4 观感）；v3.9.3 修复 v3.9.2「进入应用立即闪退」（`AbRoute` 缺 `@Serializable`
导致 NavBackStack 首帧序列化抛异常）。说明见 [docs/防烧屏v3.9.0-双UI架构说明.md](docs/防烧屏v3.9.0-双UI架构说明.md)。
组件库与架构说明见 [docs/防烧屏v3.9.0-双UI架构说明.md](docs/防烧屏v3.9.0-双UI架构说明.md)。
本仓库不提供安装包，安装与更新只在镜像仓库 Releases：
https://github.com/Xposed-Modules-Repo/io.github.wumisc.antiburn/releases

## License

MIT
