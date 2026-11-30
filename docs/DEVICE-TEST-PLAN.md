# TargetedHide Manager 2.4 device test plan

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
- Remove a default rule from one test app while keeping that rule in the current default template; add a separate app-specific rule.
- Run ordinary sync; confirm the removed default rule is restored, the app-specific rule remains, and no existing rule is removed.
- Add a new default rule, run ordinary sync twice, and confirm it appears once (no duplicate entries).
- Confirm de-duplication uses rule type plus full path: same-path opposite-type entries remain distinct and are surfaced by conflict analysis.
- Confirm the per-app preview appears and only confirmation writes the merged configuration.
- Run Force Sync separately and confirm it still replaces the app's complete rule set with the current default template.

## 6. Refresh and app categories

- Select several apps and save them.
- Click Refresh status; confirm saved apps appear at the top.
- Use the top-left category menu to switch All / System / Third-party; confirm only the visible app list changes.

## 7. Backup and restore

- Create a manual backup and confirm it appears in the configured backup folder.
- Change a test app's rules.
- Restore the previous backup and confirm `target.txt`, app rule files and Manager default template return to the saved state.
- With Auto Backup enabled, confirm restore first creates a persistent snapshot of the current state. With Auto Backup disabled, confirm it does not add a history file but still keeps in-memory rollback data.

## 8. Functional compatibility

- Force-stop and relaunch the target app after each applied config change.
- Test file manager listing separately from direct file open/read because root-based directory listing may run outside the target app process.
- Verify WeChat can still read/download its required directories before applying broad rules to the real WeChat app.


## 9. Rule-list scrolling (2.1)

- Add enough black/white rules to exceed the visible rule-list area.
- Confirm the rule list scrolls vertically and the scrollbar is visible.
- Confirm the add black/white rule button and reverse-whitelist button remain visible without scrolling the surrounding dialog.
- Add, remove and review rules after scrolling; confirm counts and preview use the complete rule set.
- Repeat on a smaller-height phone display and confirm the fixed action buttons are not obscured.

## 10. Auto Backup switch (2.1)

- Confirm Auto Backup is enabled by default after upgrading from 2.0.
- With Auto Backup enabled, edit a test app's rules and confirm a transaction snapshot is added to the backup folder.
- Turn Auto Backup off, edit rules and confirm no new automatic snapshot file is created.
- Confirm the setting remains off after closing and reopening Manager or rebooting the phone.
- Confirm manual full backup still creates a backup while Auto Backup is off.
- With Auto Backup off, perform a successful restore and confirm no additional persistent safety snapshot is created.
- Confirm manual restore remains available and that the failure rollback path still retains the previous bytes in memory.
- Turn Auto Backup on again and confirm automatic snapshots resume.


## 11. Default-rule list scrolling (2.2)

- Open Settings > Default Rule Template and add enough default rules to exceed the visible list area.
- Confirm the default-rule list scrolls vertically inside its own viewport.
- Confirm the Add Default Blacklist/Whitelist and Reverse Whitelist buttons remain visible below the scrolling list.
- Scroll to older and newer entries; confirm every rule remains present and can be removed.
- Add rules after scrolling and confirm the count and preview include the complete list.
- Repeat on a smaller-height phone display and confirm the dialog actions and fixed rule-entry buttons remain accessible.


## 12. Forced default-rule sync (2.3)

- Create a default template containing at least two rules and sync it to two test apps using normal sync.
- In one app, remove a default rule and add an app-specific rule. In another app, remove a different default rule.
- Run ordinary sync and confirm any removed rule still present in the current template is restored while app-specific additions remain intact.
- Run Force Sync and confirm the first warning explains that app-specific changes will be overwritten. Cancel once and verify no configuration changed.
- Run Force Sync again, inspect each app's preview, and confirm the removed default rules are shown as restored while app-specific rules are shown as removed.
- Confirm final preview for every target app matches the current default template exactly.
- Confirm a blocking `!`-precedence conflict in the default template prevents forced sync.
- Confirm the confirmed force sync uses the existing backup setting, writes and verifies each package file, and can roll back on a simulated write failure.
- Repeat with an empty default template on test apps only; verify the preview clearly warns that the force sync will clear target-app rules.


## 13. Default-rule incremental sync and About UI (2.4)

- Open Settings and confirm the About entry appears above Backup & Restore.
- Open About; confirm the heading is “寄语”, the author link remains, and one additional clickable project-repository line opens the TargetedHideManager repository.
- Confirm tested Root environments show “SukiSU LKM/GKI” and “Magisk 30.6”, and the TargetedHide v3 link remains available.
- Confirm ordinary-sync and force-sync hints are initially collapsed and expand independently from their circular exclamation icons.
- Confirm Backup & Restore has a collapsed safety note at the section heading; opening it shows the existing automatic-backup caveats without occupying space while closed.
- For ordinary sync, confirm it adds missing defaults and restores current-template defaults previously removed per app, while preserving app-specific rules and any old rules not in the current template.
- Repeat ordinary sync and confirm no duplicate rules are added.
- For force sync, confirm the complete replacement behavior and the existing warning/preview/transaction flow are unchanged.


## 14. About links, SukiSU label and Settings hints (2.4)

- In Settings, verify About is positioned above Backup & Restore.
- In About > Author, verify the existing author link and button remain unchanged, with exactly one additional “项目地址：TargetedHideManager” text link beneath the author link.
- Tap the project link and verify it opens `https://github.com/bitlocker-fuck-you/TargetedHideManager`.
- Verify the Root environment list shows one combined “SukiSU LKM/GKI” row and a separate “Magisk 30.6” row.
- Verify the ordinary-sync hint, force-sync hint, and backup safety note are collapsed initially, and each expands/collapses independently from its circular exclamation icon.
