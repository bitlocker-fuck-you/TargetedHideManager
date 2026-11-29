# TargetedHide Manager 2.0.0

TargetedHide Manager 是一个独立的 Android 图形化配置工具，用于管理 [VisionR1/TargetedHide](https://github.com/VisionR1/TargetedHide) 的目标应用和文件隐藏规则。

**它不是新的 Zygisk 模块，不会修改 TargetedHide 的 native hook、Zygisk、SukiSU 或内核。** Manager 负责保存规则、合并规则、冲突检查、预览、备份和生成配置；TargetedHide 负责在目标应用进程中执行最终配置。

## 2.0.0 本次升级

- **黑名单和白名单共存**：一个应用可以同时配置多条黑名单和白名单，不再要求二选一。
- **统一规则列表**：所有需要隐藏/放行的文件和文件夹显示在同一个列表，分别标记「黑」或「白」。
- **规则总预览**：展示变更统计、最终生成的配置文本、权限解释和黑白名单冲突。
- **反向白名单**：选择一个目录作为管理范围，再逐个选择多个需要保留的子目录。Manager 生成一条父目录黑名单和多条 `!` 子目录例外规则；未选择的同级内容以及后来新增的同级目录默认隐藏。
- **Manager 内部默认规则**：默认模板保存在应用私有目录的 `manager-state.properties`，不使用模块 `path.txt` 作为模板数据库。
- **新应用自动套用默认规则**：把模板复制到应用独立配置并生成最终规则文件。
- **默认规则同步**：修改模板只保存模板；同步已有应用时先逐应用预览最终配置，再确认写入。
- **应用分类**：左上角菜单可切换全部应用、系统应用和第三方应用，不占用首页常驻空间。
- **刷新后置顶**：点击「刷新状态」重新读取 `target.txt`，已纳入管理的应用自动排到列表顶部。
- **设置页**：提供默认规则、备份、恢复备份和自定义备份目录。
- **事务安全**：正式写入前生成备份；写入后回读校验；失败时尝试恢复写入前内容。

## TargetedHide 配置接口与重要行为

本项目按 TargetedHide 当前公开配置说明工作：

- `/data/adb/modules/targetedhide/config/target.txt` 决定哪些应用启用隐藏。
- `path.txt` 是没有独立应用规则文件时使用的共享规则文件。
- `包名.txt` 是应用独立规则文件；只要该文件存在（即使为空），它就会完全替代 `path.txt`，不会与 `path.txt` 自动合并。
- 规则行以 `!` 开头表示例外放行；官方说明 `!` 例外优先于所有隐藏规则，不受行顺序影响。

因此，Manager 2.0 不会把默认规则模板写入模块的 `path.txt`。首次启动时，如果 Manager 自己的数据库尚不存在，会**一次性读取旧 `path.txt` 并导入 Manager 默认模板**，不会修改旧 `path.txt`。对原来依赖共享 `path.txt` 的已管理应用，Manager 会备份并生成内容等效的独立 `包名.txt`；原来已有 `包名.txt` 的应用则保留其独立规则，不会擅自与全局模板合并。之后新增应用也会生成完整的独立配置，因此所有已管理应用都不再依赖共享 `path.txt`。

官方配置说明：<https://github.com/VisionR1/TargetedHide#configuration>

### `!` 规则优先级

`!` 例外规则优先于普通隐藏规则。例如：

```text
/storage/emulated/0/Download
!/storage/emulated/0/Download/download-weixin
```

整个 `Download` 对目标应用隐藏，但 `download-weixin` 及其内部内容仍可访问。

反向白名单选择 `000` 并保留 `003` 时，生成：

```text
/storage/emulated/0/000
!/storage/emulated/0/000/003
```

`001`、`002` 以及未来新增的同级目录会被隐藏；`003` 及其子内容放行。

**冲突处理：** 如果一个黑名单路径位于白名单路径内部，TargetedHide 的 `!` 例外会覆盖该黑名单。Manager 会把这种无法实现预期的规则标记为阻断性冲突，不允许直接应用。白名单如果没有位于任何黑名单路径内部，也会提示它可能没有实际放行作用。

## 当前界面与操作

1. 打开 Manager，在 SukiSU 弹窗中授予 Root。
2. 首页左上角切换应用分类；搜索应用或勾选目标应用。
3. 点击「保存目标应用」查看纳入/移除预览；新应用会复制 Manager 默认模板并生成独立配置。
4. 点击某个应用的「规则」，在统一列表中添加黑名单或白名单。
5. 使用「反向白名单」选择管理范围，再多次添加需要保留的子目录。
6. 点击「预览变更」，检查规则差异、最终配置、权限解释和冲突，再确认应用。
7. 应用配置后，强行停止并重新打开目标应用，让 TargetedHide 重新读取规则。
8. 在「设置」中编辑默认模板；保存模板不会影响已存在应用。需要更新已存在应用时，单独选择「同步默认规则到已有应用」。

## 默认规则的数据模型

Manager 内部将规则分为：

- **默认规则快照**：某个应用上次同步时复制的模板内容。
- **应用专属规则**：只针对该应用额外添加的规则。
- **已排除的默认规则**：用户在某个应用中移除默认规则时记录的抑制项。

最终配置 = 默认规则快照（排除已抑制项） + 应用专属规则。同步默认规则会更新快照，但保留应用专属规则和用户对默认规则的单应用排除设置。

Manager 的内部数据库位于应用私有目录，不会直接暴露给 TargetedHide。模块执行时仍然读取 `target.txt` 和每应用的 `包名.txt`。

## 备份与恢复

- 默认备份目录：`/storage/emulated/0/TargetedHideManager/backups`
- 可以在设置中选择其他内部共享存储目录。
- 每次配置事务自动备份本次将修改的文件及 Manager 内部数据库；手动完整备份会收集配置目录下全部 `.txt` 文件及 Manager 数据库。
- 恢复前会先自动备份当前状态；完整备份恢复时还会移除备份建立后新增加的 `.txt` 配置文件。
- 恢复时验证路径均位于模块配置目录的直接子文件中，避免备份文件写入任意系统路径。

## 已知限制与注意事项

- 当前 Root 文件浏览器从 `/storage/emulated/0` 开始，新增的可视化规则路径选择仅支持内部共享存储中的文件/目录。旧配置中已有的其他绝对路径会保留，但需要谨慎编辑。
- 本工具无法保证每个应用、媒体数据库、系统文件选择器或 SAF 访问路径的表现完全一致。请在目标应用中实测文件读取、图片选择、视频选择和分享功能。
- `!` 的优先级高于所有黑名单，因此白名单父目录内部的黑名单不能实现二次隐藏；冲突检查会阻止此类配置写入。
- 如果隐藏 `/data/app` 等应用安装目录，TargetedHide 官方要求对目标应用自身添加例外，否则目标应用可能无法访问自己的安装文件并崩溃。不要随意添加系统级隐藏规则。
- 某些 Root 文件管理器使用 `su -c ls` 列目录，可能仍显示名称；这不代表目标应用能够直接访问文件。
- 个别应用具备反 Hook/反篡改机制，可能检测注入并拒绝启动。
- Manager 仅生成 TargetedHide 配置，不提供模块本身的兼容性保证。

## 构建要求

- Android Studio（建议 2024.2 或更新版本）
- JDK 17
- Android SDK Platform 35
- Android Gradle Plugin 8.7.3
- Gradle 8.9

### Windows PowerShell

在 Android Studio 的 SDK Manager 中安装 Android SDK Platform 35 和 Build Tools 35.0.0，确认 JDK 17 可用，然后在项目根目录运行：

```powershell
Set-ExecutionPolicy -Scope Process Bypass
.\build.ps1
```

生成 APK：

```text
app/build/outputs/apk/debug/app-debug.apk
```

### 命令行

```bash
gradle :app:assembleDebug
```

### GitHub Actions

把项目推送到 GitHub 的 `main` 或 `master` 分支，或者在 Actions 页面手动运行 `Build Debug APK`。构建成功后下载 Artifact：`targetedhide-manager-debug-apk`。

**本交付环境没有 Android SDK / Android Gradle Plugin / Gradle 安装，因此本次交付的是完整源码项目，未声称已生成或验证 APK。**

## 许可

Manager 自身代码按 MIT License 发布。TargetedHide 是独立上游项目，版权和许可仍归其作者所有；本项目不包含 TargetedHide 的模块二进制或源码。
