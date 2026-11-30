# TargetedHide Manager 2.4 architecture

## Responsibilities

- Manager owns the persistent rule model, default template, per-app default snapshots, application-specific additions, suppressions, conflict analysis, preview and backups.
- TargetedHide remains the executor. Manager writes `target.txt` and one complete per-app `<package>.txt` file for each selected target.
- Manager does not use module `path.txt` as its ongoing default-rule database.

## Persistent data model

`manager-state.properties` is stored in the app's private files directory.

For each app, the model keeps:

1. `appliedDefaults`: the accumulated set of default rules copied to the app by initialization and additive sync.
2. `customRules`: rules added specifically to the app.
3. `suppressedDefaults`: default entries explicitly removed for that app.

The effective configuration is the de-duplicated union of applied defaults that are not suppressed and app-specific rules.

## First-run migration

When the Manager database does not exist:

- Read module `path.txt` once and import its entries into the Manager default template.
- Read each existing per-app `.txt` file as that app's own custom configuration. This preserves TargetedHide's documented replacement behavior.
- For existing target apps without a per-app file, copy the imported template as their applied-default snapshot and materialize an independent package file with the same effective rules.
- Back up the migration write, then leave module `path.txt` untouched. This removes managed apps' runtime dependency on the shared file.

Newly selected apps receive a snapshot of the current Manager default template and a generated per-app configuration file.

## TargetedHide rule semantics

A normal line hides a matching path/package. A line prefixed with `!` is an exception and always wins over hide rules. Consequently, a blacklist path inside a white-listed subtree cannot take effect. Manager blocks this contradictory combination in preview.

A white rule without a broader hidden ancestor may be redundant; Manager warns about it.

## Transaction behavior

Before a configuration transaction:

- capture prior bytes of all module files about to be changed;
- capture the current Manager state file;
- when Auto Backup is enabled, persist a transaction snapshot in the configured backup folder.

Then write the module files, read them back and compare the bytes, and persist the Manager state. If any step fails, attempt to restore every captured file and the previous Manager state. The in-memory rollback data is retained regardless of the Auto Backup setting.

Auto Backup defaults to enabled for compatibility with 2.0. When disabled, ordinary configuration commits and restores do not add persistent history snapshots; manual full backups remain available. Disabling Auto Backup removes the extra protection of a persistent pre-operation snapshot if the app or device is terminated mid-operation, but it does not disable the in-process failure rollback path.

Manual full backups include module `.txt` files and Manager state; restoring one also removes `.txt` files created after that full snapshot. Restores validate that module file paths are direct children of TargetedHide's config directory. Automatic transaction snapshots contain only files modified by that transaction and are created only when Auto Backup is enabled.

## Limits

The visual file picker currently browses `/storage/emulated/0`. Existing imported absolute paths outside that tree are preserved, but the visual picker does not create new ones. Actual runtime behavior still depends on the installed TargetedHide release and must be tested on-device.


## Default-rule editor layout (2.2)

The Settings > Default Rule Template editor places the rule rows inside their own vertically scrollable viewport. The add-default-rule and reverse-whitelist actions remain outside that viewport, so a long template does not push the rule-entry actions out of reach. The viewport height uses the same screen-aware sizing helper as the per-app rule editor.


## Default-rule sync modes (2.4)

Ordinary sync is additive: it appends each current-template rule missing from an app to `appliedDefaults`, and clears the suppression flag for that same rule so defaults removed at the app level are restored. Existing applied defaults, app-specific rules, and historical rules that are no longer present in the current template remain untouched. Identity is `rule type + full path`, so opposite rule types for the same path remain distinct and are assessed by conflict analysis. The force-sync mode remains intentionally destructive and explicit: it replaces `appliedDefaults` with the current template, clears `customRules`, and clears `suppressedDefaults`, making each target app's effective configuration exactly match the current default template. Before commit, the UI shows an explicit warning and a per-app preview of rule changes and final config. The normal transaction layer still performs the configured persistent backup, write/read-back verification, and in-process rollback.


## About 页面（2.4.0）

设置页提供更靠前的关于入口，显示应用版本、作者资料、项目仓库链接、项目寄语、已测试 Root 环境（SukiSU LKM/GKI、Magisk 30.6）及适配的 TargetedHide v3 发布页面。同步方式与备份安全说明以默认收起的圆形感叹号提示展开。外部链接通过 Android ACTION_VIEW 交给系统处理。
