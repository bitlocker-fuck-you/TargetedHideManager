# Changelog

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
