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
