## 2.4.0

- Changed ordinary default-rule sync to an additive merge: for every managed app, append current-template rules missing from that app without deleting or overwriting existing app-specific rules or previously applied defaults.
- Ordinary sync now re-adds current-template defaults that were previously removed from an individual app, while retaining unrelated custom rules and historical rules no longer present in the current template.
- Rule de-duplication uses rule type plus the complete path, so a blacklist and whitelist for the same path are not incorrectly treated as duplicates; conflicts are still surfaced by the unified preview.
- Kept Force Sync as the explicit full-replacement mode, including its warning, per-app preview, backup setting, read-back verification and rollback transaction.
- Added compact, initially collapsed explanations for ordinary sync, force sync and the backup-safety note.
- Moved the About entry higher in Settings; changed the About heading to “寄语”, added a one-line clickable project-repository link under the author, and combined the tested SukiSU environments as “SukiSU LKM/GKI”.

## 2.3.0

- Added a Settings > About page showing the app version, author GitHub profile, project dedication, tested Root environments (SukiSU GKI and Magisk 30.6), and the supported TargetedHide v3 release link.
- Added a separate **Force Sync Default Rules** action while preserving the original non-destructive sync.
- Force sync replaces each managed target app’s effective rules with an exact copy of the current Manager default template.
- Force sync clears per-app custom rules and per-app suppressions, restoring defaults that were previously removed for an individual app.
- Added an explicit warning step and a per-app preview showing overwritten custom rules, restored default rules, rule differences, final TargetedHide config, and conflict checks before writing.
- Force sync remains protected by the existing configuration transaction, backup setting, read-back verification, and rollback path.

## 2.2.0

- Added an independent vertical scroll area to Settings > Default Rule Template. Large default-rule lists can be browsed and edited without expanding the whole dialog.
- Kept the Add Default Blacklist/Whitelist and Reverse Whitelist actions outside the scrolling area so they remain accessible regardless of the number of rules.
- Reused the screen-aware rule-list viewport sizing used by the per-app rule editor.

# Changelog

## 2.1.0

- Added an independent, vertically scrollable viewport to the per-app rule list. The add-rule and reverse-whitelist actions remain visible below the list, regardless of the number of rules.
- Added a persistent Auto Backup switch in Settings. It defaults to enabled to preserve the 2.0 behavior; users can turn it off to stop automatic history snapshots on configuration commits and backup restores.
- Manual full backups remain available when Auto Backup is disabled.
- In-memory rollback snapshots remain enabled for failed writes and failed restores, even when persistent automatic backups are disabled.
- Updated restore confirmation and safety descriptions to reflect the selected Auto Backup setting.

## 2.0.0

- Replaced mutually exclusive blacklist/whitelist modes with a combined per-app rule list.
- Added reverse-whitelist workflow for retaining multiple subdirectories under a hidden parent.
- Added Manager-owned default templates and per-app default snapshots.
- Added new-app default-rule initialization and explicit bulk sync preview.
- Added a unified preview with change counts, final module config, permission explanation, and `!`-precedence conflict checks.
- Moved backup/restore and backup-directory settings into Settings; added backup history.
- Added app category menu and selected-app sorting after status refresh.
- Added pre-write snapshots, read-back verification, and rollback attempts.
- One-time migration imports legacy `path.txt` as Manager defaults without modifying the module file.
