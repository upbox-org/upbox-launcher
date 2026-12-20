# Upstream drift report: Lawnchair 16-dev

Read-only drift check for Wobblechair on top of the pinned Lawnchair `16-dev`
commit. It records what a rebase onto the newest `16-dev` commit would cost;
it does not change `upstream.lock`, `patches/` or `overlay/`.

## Pinned vs newest upstream

| State | Commit | Commit date (UTC) | Notes |
| --- | --- | --- | --- |
| Pinned in `upstream.lock` | `0437e045599be0bccf5f5d79b06b4c80a1c71619` | 2026-12-13 00:21:29 | Current Wobblechair base |
| Newest on `16-dev` | `e9b4e237bfc5dbdce9f20e6c7623c6fd125f772c` | 2026-12-20 00:18:18 | 11 commits after the pin |

## Method

- Cloned `LawnchairLauncher/lawnchair` and checked out newest `16-dev` in a
  throwaway worktree under `/tmp`, including submodules.
- Copied `overlay/` onto that base. No overlay path shadowed an upstream file.
- Applied `patches/` in `scripts/apply.sh` order with `git apply` checks
  (`--check --verbose` for strict clean/offset detection and `--3way` for the
  actual stack). Only the two conflicts below were resolved in the throwaway
  worktree so later patches could be tested.
- Compiled the resolved throwaway tree with Gradle; no overlay source was
  changed.

## Per-patch result

`clean` means strict `git apply --check` succeeded without offset. `offset`
means strict apply succeeded with line offsets only. `fail` means
`git apply --3way` left conflicts.

| Patch | Result | Detail |
| --- | --- | --- |
| `0001-upbox-hooks` | clean | |
| `0002-upbox-version` | clean | |
| `0010-badge-drawable` | clean | Submodule patch |
| `0011-badge-settings` | clean | |
| `0100-gestures-prefs` | clean | |
| `0101-gestures-actions` | clean | |
| `0102-gestures-touch` | clean | |
| `0103-gestures-settings` | clean | |
| `0104-gestures-test-pad` | clean | |
| `0105-gestures-unit-tests` | clean | |
| `0200-drawer-bottom-search` | offset | `ActivityAllAppsContainerView.java` -4/-8, `FloatingHeaderView.java` -3 |
| `0201-drawer-single-tab` | clean | |
| `0300-fonts-fontsource` | clean | |
| `0400-popup-fit-scroll` | clean | |
| `0401-sheet-keyboard` | clean | |
| `0500-backup-restore` | clean | |
| `0600-nogoogle-search` | clean | |
| `0610-nogoogle-store-links` | clean | |
| `0620-nogoogle-modes-workspace` | clean | |
| `0630-remove-gms-font-certs` | clean | |
| `0650-wobblechair-name` | clean | |
| `0700-style-hooks` | clean | |
| `0710-folder-close-animation` | clean | |
| `0711-folder-badge-animation` | clean | |
| `0720-folder-shape-text` | offset | `FolderPagedView.java` +4 |
| `0800-swipe-actions` | clean | |
| `0801-webhook-cleartext` | clean | |
| `0900-drawer-org` | offset | `ActivityAllAppsContainerView.java` -4/-8 |
| `1000-search-hooks` | clean | |
| `1100-fallback-icons` | fail | `4e3861bb2266bf31e5fe0f60a3e19eafd2915653` (#7701), `lawnchair/src/app/lawnchair/icons/LawnchairIconProvider.kt` |
| `1200-data` | clean | Cascades if `1100` is skipped |
| `1400-branding` | clean | |
| `1500-direct-boot` | clean | |
| `1501-debug-strictmode` | clean | |
| `1600-recents-animation-start` | clean | |
| `1610-protolog-guard` | clean | |
| `1620-recents-recovery` | clean | |
| `1630-recents-status` | fail | `4e3861bb2266bf31e5fe0f60a3e19eafd2915653` (#7701), `lawnchair/src/app/lawnchair/ui/preferences/components/reorderable/ReorderablePreference.kt` |
| `1640-recents-fixes` | clean | |
| `1650-recents-background` | clean | Cascades if `1630` is skipped |
| `1660-recents-stability` | clean | Cascades if `1630` is skipped |
| `1670-recents-power-tools` | clean | |
| `1700-recents-bg-transition` | clean | |
| `1710-recents-onehanded-gestures` | clean | |
| `1720-recents-icon-strip` | clean | |
| `1730-recents-modes-search-sort` | clean | |
| `1740-recents-preview-blur` | clean | |
| `1750-recents-live-tile-recovery` | clean | |
| `1760-recents-deferred-reset-guard` | clean | |

Cascade behavior without conflict resolution: a raw `scripts/apply.sh` stops
at `1100-fallback-icons`. If `1100` is skipped, `1200-data` also fails on
`PreferenceNavigation.kt` because it relies on `upboxFallbackRoutes()`. If
`1630-recents-status` is skipped, `1650-recents-background` and
`1660-recents-stability` also fail on `QuickstepPreferences.kt`. All three
apply cleanly once their predecessor is resolved.

## Failing patches and effort

Effort scale: S = small, local edit; M = medium, needs reconciling an upstream
refactor; L = large rewrite.

| Failing patch | Upstream commit | File and conflict | Effort |
| --- | --- | --- | --- |
| `1100-fallback-icons` | `4e3861bb2266bf31e5fe0f60a3e19eafd2915653` (#7701) | `LawnchairIconProvider.kt`: upstream rewrote `getIcon` around `val baseIcon` (lines 158-177) and added `ptis` to the state fingerprint (lines 244-245). Reinsert the one-line fallback hook and append `fb=` to the fingerprint. The `IconPackProvider.kt` hunk applies with offset -2. | S |
| `1630-recents-status` | `4e3861bb2266bf31e5fe0f60a3e19eafd2915653` (#7701) | `ReorderablePreference.kt`: upstream added `allowReorder` and `showReset`, moved the Reset block inside `if (allowReorder)` and restructured the composable (lines 40-48, 73, 133). Reconcile Wobblechair's `enabled` gate with the new reset condition and place it in the new block. The other files in the patch apply cleanly. | M |

Estimated total rebase effort: **S to M** (two conflicts, both from the same
upstream commit; plus refreshing three offset patches).

## Upstream changes since the pin

| Commit | Date (UTC) | Summary | Hook areas and overlap |
| --- | --- | --- | --- |
| `42ae7d4c1a` | 2026-12-16 | error_prone_annotations 2.54.0 | Build dependency only; no hook overlap |
| `813ba5afc1` | 2026-12-17 | androidx.core core-ktx 1.20.0 | Build dependency only; no hook overlap |
| `e470c4159e` | 2026-12-17 | README note on PR reviews | Docs only |
| `4e3861bb22` | 2026-12-19 | fix(icons): improve and finalize themed icons behavior (#7701) | Preferences/icons and submodule gitlink. Conflicts with `1100` and `1630`; touches files behind `1400`, `1660`, `0010` but those hunks apply cleanly |
| `aaa3dc860b` | 2026-12-19 | androidx.activity activity-compose 1.13.1 | Build dependency only; no hook overlap |
| `5c2b939371` | 2026-12-19 | refactor: cleanup tilt to switch pages (#7722) | All apps header cleanup causes offsets in `0200`/`0900`; also moves tilt controller and simplifies Home screen preference/strings. No conflict |
| `d4f5d27454` | 2026-12-19 | protobuf monorepo 4.37.1 | Build dependency only; no hook overlap |
| `e40f97c153` | 2026-12-19 | Avoid class literals in lazy initialisers in TaskSnapshotCompat (#7724) | Recents/quickstep shared compat; no Wobblechair hook touches this file |
| `88e44cc608` | 2026-12-19 | Fix dead coding standards link | Docs only |
| `888e239bcc` | 2026-12-19 | Show notification dots on apps in opened app drawer folders (#7714) | All apps/folders: `BubbleTextView.java`, `FolderPagedView.java`. Causes offset +4 in `0720`; no conflict |
| `e9b4e237bf` | 2026-12-20 | New Crowdin translations (#7729) | Translations including `values-de` and preference strings; no patch conflict |

Upstream fixes Wobblechair would gain:

- Notification dots now appear on apps in opened app drawer folders, with
  drawer-sized dots and status descriptions (#7714). Directly useful for the
  Wobblechair drawer and folder styling hooks.
- The themed icon system is more consistent (#7701): revised monochrome and
  themed icon resolution, clock/calendar handling, force-monochrome behavior,
  a new "What to apply first" setting, and improved icon pack clock drawables.
  This overlaps the fallback icon hooks and the themed icon preferences.
- Tilt to switch pages was cleaned up and the controller moved into the
  Lawnchair source set (#7722); the all-apps header also lost stale comments.
- TaskSnapshotCompat lazy initialization cleanup (#7724).
- Updated dependency versions and refreshed translations, including German.

## Compile check

In the throwaway worktree with the full stack applied (only the two conflicts
above resolved there), this compile task passed:

```text
/home/dennis/bin/vm-build ./gradlew --max-workers=2 --console=plain compileLawnWithQuickstepGithubDebugSources
```

Result: `BUILD SUCCESSFUL in 3m 2s`, including
`compileLawnWithQuickstepGithubDebugKotlin` and
`compileLawnWithQuickstepGithubDebugJavaWithJavac`. No overlay source changes
were required. A full release build, signing check and module build were not
run as part of this drift check.

## Recommendation

Rebase is cheap and can be done soon. Both conflicts come from the same
upstream commit (`4e3861bb22`, #7701), the conflict fixes are localized to two
small hooks, and the overlay compiles unchanged once they are reconciled.
Resolve `1100` then `1630`, refresh `0200`, `0720` and `0900` to remove offsets,
then run the normal apply, budget, test, build and module checks. The main
benefit is the folder notification dot fix and the finalized themed icon
behavior.
