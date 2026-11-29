# TargetedHide Manager 2.0 device test plan

Run these checks on a test app first. Do not start by targeting a critical system app.

## 1. First-run migration

- Install the Manager over an existing TargetedHide setup.
- Confirm legacy `path.txt` entries appear in Manager > Settings > Default rules.
- Confirm existing target apps without a per-app file receive a package-specific file with the same effective rules as the old shared `path.txt`.
- Confirm the original module `path.txt` remains unchanged and is no longer used by managed targets.
- Confirm existing `<package>.txt` rules remain app-specific and are not silently merged with the imported defaults.

## 2. Combined black/white rules

For a test app, add:

```text
/storage/emulated/0/Download
!/storage/emulated/0/Download/download-weixin
/storage/emulated/0/Pictures
!/storage/emulated/0/Pictures/pictures-weixin
```

Confirm the UI shows all four entries in one list with 黑/白 annotations and the generated per-app file contains all four rules.

## 3. Reverse whitelist

Create a test directory:

```text
/storage/emulated/0/THM-Test/000/001
/storage/emulated/0/THM-Test/000/002
/storage/emulated/0/THM-Test/000/003
```

Choose `000` as the reverse-whitelist range and retain `003`.

Expected generated rules:

```text
/storage/emulated/0/THM-Test/000
!/storage/emulated/0/THM-Test/000/003
```

Test visibility from the target app, then create `004` and confirm it is hidden while `003` remains accessible.

## 4. Conflict handling

- Add a white rule for `/storage/emulated/0/THM-Test/000/003` beneath a black rule for `/storage/emulated/0/THM-Test/000`.
- Add a black rule for `/storage/emulated/0/THM-Test/000/003/private`.
- Confirm preview reports the black child as ineffective because the `!` exception wins, and blocks application until the conflict is removed.

## 5. Defaults

- Save a default black rule and a default white rule.
- Add a new test app to target list and confirm the generated app-specific file contains the defaults.
- Edit the template but do not sync; confirm an existing app's file does not change.
- Run default sync; confirm a per-app preview appears and only confirmation writes the new combined rules.
- Confirm app-specific custom rules remain present after sync.

## 6. Refresh and app categories

- Select several apps and save them.
- Click Refresh status; confirm saved apps appear at the top.
- Use the top-left category menu to switch All / System / Third-party; confirm only the visible app list changes.

## 7. Backup and restore

- Create a manual backup and confirm it appears in the configured backup folder.
- Change a test app's rules.
- Restore the previous backup and confirm `target.txt`, app rule files and Manager default template return to the saved state.
- Confirm the restore operation first creates a backup of the current state.

## 8. Functional compatibility

- Force-stop and relaunch the target app after each applied config change.
- Test file manager listing separately from direct file open/read because root-based directory listing may run outside the target app process.
- Verify WeChat can still read/download its required directories before applying broad rules to the real WeChat app.
