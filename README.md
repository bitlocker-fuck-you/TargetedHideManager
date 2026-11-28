# TargetedHide Manager 1.0.0

一个独立的 Android 图形化配置工具，用于管理 [VisionR1/TargetedHide](https://github.com/VisionR1/TargetedHide) 的配置文件。

**它不是新的 Zygisk 模块，也不会修改 TargetedHide 的 native hook、Zygisk Next、SukiSU 或内核。** 它通过 SukiSU 授予的 `su` 权限，读取和写入：

```text
/data/adb/modules/targetedhide/config/
```

## 当前功能

- 列出设备上已安装的用户应用和系统应用（包含包名、图标和搜索）。
- 勾选多个目标应用，保存到 `target.txt`。
- 对任意已安装应用单独设置规则。
- 黑名单模式：逐项隐藏所选文件或文件夹。
- 白名单模式：隐藏一个选定的范围目录，再通过 TargetedHide 的 `!` 例外规则放行该目录内选择的文件/子目录。
- 使用 Root 文件浏览器选择内部共享存储中的路径，不必手写绝对路径。
- 写配置前自动备份 `target.txt` 和对应应用规则文件。
- 支持恢复最近一次自动备份。
- 配置文件原子写入（临时文件写完后再替换原文件）。

## 白名单规则如何生成

例如选择范围目录：

```text
/storage/emulated/0/Share
```

只允许该目录下的 `WeChat` 和 `Public`：

```text
/storage/emulated/0/Share
!/storage/emulated/0/Share/WeChat
!/storage/emulated/0/Share/Public
```

这利用了 TargetedHide 官方定义的规则：普通路径隐藏；以 `!` 开头的嵌套路径作为例外放行。`!` 例外优先于隐藏规则。

## 安全限制和已知边界

- 当前文件浏览器只提供 `/storage/emulated/0` 内部共享存储路径选择；不会让用户选择 `/`、`/data`、`/system` 或整个内部存储根目录作为白名单范围。
- 白名单模式当前每个应用只支持一个范围根目录；其下可以添加多个允许的文件或子目录。
- 规则修改只影响 TargetedHide 目标应用列表中的进程。管理器保存应用规则时，会自动把该应用加入 `target.txt`。
- 保存规则后，需要强行停止并重新打开目标应用，让 TargetedHide 重新读取规则。
- 每应用规则文件存在时会完全替代公共 `path.txt`；管理器不会自动合并 `path.txt`。请留意这个 TargetedHide 原生行为。
- TargetedHide 的 root 文件管理器限制仍然存在：某些 Root 文件管理器用 `su -c ls` 浏览时，名称可能仍可见；这不代表目标应用也能读取文件。
- TargetedHide 可能被某些具备反 Hook/反篡改的应用检测到，造成闪退或拒绝启动。
- 该工具只负责生成 TargetedHide 规则，不承诺所有应用、媒体数据库或系统选择器访问路径均被拦截。请在每个目标应用中实测照片、视频、文件读取和分享功能。
- TargetedHide 官方列出 KernelSU、KernelSU Next、APatch 和 Magisk 等组合；SukiSU 属于相近生态，但仍应在你的设备上逐应用实测。管理器不替代兼容性验证。

## 构建要求

- Android Studio（建议 2024.2 或更新版本）
- JDK 17
- Android SDK Platform 35
- Android Gradle Plugin 8.7.3
- Gradle 8.9

当前交付环境没有 Android SDK / Android Gradle Plugin / Gradle 安装，因此此处生成的是完整 Android Studio 源码项目，**没有伪造或冒充已编译的 APK**。

### 构建方法 A：Windows 一键构建脚本

先在 Android Studio > SDK Manager 中安装 Android SDK Platform 35 和 Build Tools 35.0.0，并确认已安装 JDK 17。然后在项目根目录右键 PowerShell，运行：

```powershell
Set-ExecutionPolicy -Scope Process Bypass
.\build.ps1
```

脚本会下载 Gradle 8.9（约百余 MB）并构建 Debug APK。需要电脑能访问 Gradle 官方分发站点。生成的 APK 位于：

```text
app/build/outputs/apk/debug/app-debug.apk
```

### 构建方法 B：命令行已有 Gradle 的电脑

确保 JDK 17、Android SDK Platform 35 已安装，然后在项目根目录运行：

```bash
gradle :app:assembleDebug
```

### 构建方法 C：GitHub Actions

将项目上传到自己的 GitHub 仓库，推送到 `main` 或 `master`，工作流会构建 Debug APK 并上传为 Actions artifact：

- 工作流：`.github/workflows/build-debug.yml`
- Artifact 名称：`targetedhide-manager-debug-apk`

## 首次使用

1. 在 Redmi K50 Pro 上安装 Debug APK。
2. 首次打开时，在 SukiSU 弹窗中授予 Root 权限。
3. 首页应显示 Root 正常、已找到 TargetedHide。
4. 在应用列表勾选需要管理的应用，点「保存目标应用」。
5. 点某个应用右侧「规则」，选择黑名单或白名单。
6. 选择隐藏路径，或选择白名单范围目录及允许的子目录/文件。
7. 点「保存并应用」。
8. 强行停止并重新打开目标应用，实测其文件可见性。

## 恢复

首页「恢复上次备份」可以恢复最近一次管理器写入前的配置快照。若目标应用异常，也可以在 SukiSU 中停用 TargetedHide 后重启，再修复配置。

## License

本管理器自身代码按 MIT License 发布。TargetedHide 属于独立上游项目，版权和许可仍归其作者所有；本项目不包含 TargetedHide 的模块二进制或源码。
