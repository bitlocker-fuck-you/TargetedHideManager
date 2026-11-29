# TargetedHide Manager 2.0 architecture

## Responsibilities

- Manager owns the persistent rule model, default template, per-app default snapshots, application-specific additions, suppressions, conflict analysis, preview and backups.
- TargetedHide remains the executor. Manager writes `target.txt` and one complete per-app `<package>.txt` file for each selected target.
- Manager does not use module `path.txt` as its ongoing default-rule database.

## Persistent data model

`manager-state.properties` is stored in the app's private files directory.

For each app, the model keeps:

1. `appliedDefaults`: the last default-template snapshot copied to the app.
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
- save the snapshot to the configured backup folder.

Then write the module files, read them back and compare the bytes, and persist the Manager state. If any step fails, attempt to restore every captured file and the previous Manager state.

Manual full backups include module `.txt` files and Manager state; restoring one also removes `.txt` files created after that full snapshot. Restores validate that module file paths are direct children of TargetedHide's config directory. Automatic transaction snapshots contain only files modified by that transaction.

## Limits

The visual file picker currently browses `/storage/emulated/0`. Existing imported absolute paths outside that tree are preserved, but the visual picker does not create new ones. Actual runtime behavior still depends on the installed TargetedHide release and must be tested on-device.
