# paneSearch (wave 63, CFG-67): auditing settingsCore.md note #4's "not done" list, and closing what was still open

Source: "keep building, do the next wave" with no new feedback — a real, verified-still-open backlog item picked up on initiative.
`settingsCore.md` (wave 56) note #4 said: *"A pane that wants its rows searched declares them (`paneEntries`) and draws them with the
same id (`ActionRow(flashId)`). Done for Backup, Access and Open with. Not done: Themes (another stream's file), Drawer shortcuts,
Workspaces, the dock panes and the Search providers panes."* Six waves have shipped settings work since (profiles w57, settingsTabs
w57, settingsPolish w58, polish60 w60), so before touching anything the list was re-audited against the current code, not trusted
as written.

## The audit

`grep -rn "\.paneEntries(" --include=*.kt app feature-grid feature-dock` plus a read of `SettingsRowMeta.paneEntries()` (the second,
table-driven way a pane gets its entries, used by Backup, Access, Themes, Search folders and Search history — the fluent
`.paneEntries(...)` call the first grep finds is only the other of the two mechanisms, used by Drawer shortcuts, Profiles, Search
providers and Capabilities) against wave 56's five-item list:

| Item | Status found | Where |
| --- | --- | --- |
| Themes | **Already done** | `SettingsRowMeta.paneEntries()["Themes"]`, drawn by `ThemesPane`'s `ActionRow(flashId = ...)`. Wave 58 (CFG-67, `settingsPolish.md`). |
| Drawer shortcuts | **Already done** | `PuckActionsPane.kt`'s fluent `.paneEntries(...)`, one entry per ring segment plus Reset. Wave 58. |
| Workspaces (renamed Profiles, wave 57) | **Already done** | `DesktopSettingsPane.kt`'s `profilesCategory()`, fluent `.paneEntries(...)`, five section-level entries. Wave 58. |
| Search providers panes | **Already done** | `SettingsCategories.kt:731`, fluent `.paneEntries(...)`, one entry per discovered provider app. Wave 58. |
| The dock panes | **Still open** | `desktopCategory()`'s "Dock" and "App groups" `SettingItem.Pane`s had no `.paneEntries()` at all. |

So four of the five were already closed by wave 58's `settingsPolish` stream (which, reasonably, used the phrase "Radar panes" for
what wave 56 had called "Search providers panes", and folded Profiles in under its new name) — and the task's own background notes
about Themes/Drawer shortcuts/Profiles already suspected as much. Capabilities (wave 57) added a fifth fluent example not on wave
56's original list at all. The one genuine gap was "the dock panes": `desktopCategory()`'s "Dock" page (the dock's switches, cards
and two action rows) and "App groups" page (the user's groups and sessions) still had no declared content, so a Settings search for
"edit dock" or "new group" could not find and flash the row inside them, the same problem the other panes had before wave 58.

## Decision: close "the dock panes" the same way wave 58 closed Profiles, at section granularity

Two shapes exist among the already-working examples: **per-dynamic-item** (Search providers, one entry per discovered app;
Capabilities, one per capability — genuinely "a specific item inside a gallery") and **static, section-level** (Backup's five
import/export actions; Profiles' "Your profiles", "Suggested app groups" etc., where the list itself flashes as one row, not a row
per workspace). Dock and App groups fit the second shape:

- **Dock** has no gallery of named items at all — `DockOptionsBody` (the switches and sliders) is shared verbatim with the dock's
  own bottom sheet (wave 55, `dockSheet.md`) and is that sheet's own search surface, not this page's; declaring it a second time
  here would be busywork for content that is not this pane's own. Its only two genuinely static, named rows are "Edit dock" and
  "Add apps to the dock" (the same shape as Backup's action rows), so those two are declared.
- **App groups** has real user data (the groups and the saved sessions) but, following the precedent Profiles already set for its
  own "Your profiles" list, the list itself is not declared content — it is the user's own data, not something the product is
  offering to search inside (nobody searches Settings for the name of a group they made themselves; they open the App groups page
  directly). What is declared is the pane's five static rows: "Your groups" (the whole list, flashed as one row, exactly as
  Profiles' "Your profiles" is), "New group", "Show groups on the home", "Schedule an app" and "Sessions" (the whole list).

Changed:
- `feature-dock/.../DockPages.kt`: two new `DockPageTags` ids (`GROUP_LIST`, `SESSION_LIST`; `EDIT`, `ADD_APPS`, `GROUP_NEW`,
  `GROUP_SHELF` and `SCHEDULE` already existed as test tags and are reused as flash ids too, the same double-duty `ProfileTags`/
  `ProfilePaneIds` already do). `Modifier.paneFlash(id)` added to the Dock page's two action rows and the App groups page's list,
  New group button, shelf switch, schedule row and sessions list.
- `app/.../SettingsRowMeta.kt`: `PaneIds.DOCK_EDIT` / `DOCK_ADD_APPS` / `APPGROUPS_LIST` / `APPGROUPS_NEW` / `APPGROUPS_SHELF` /
  `APPGROUPS_SCHEDULE` / `APPGROUPS_SESSIONS`, aliasing the `DockPageTags` constants (the same indirection `PROFILES_*` already
  uses for `ProfilePaneIds`).
- `app/.../DesktopSettingsPane.kt`: `desktopCategory()`'s "Dock" and "App groups" `SettingItem.Pane`s each get a fluent
  `.paneEntries(...)` call (the same mechanism Profiles, Drawer shortcuts, Search providers and Capabilities use), with a short
  synonym list per entry.
- `docs/Spec.md`'s CFG-67 row extended to name Dock and App groups; `docs/SPEC_STATUS.md`'s CFG-67 note extended the same way;
  `docs/TEST_COVERAGE.md` regenerated with `tools/spec_coverage.py` (it also silently corrected a one-test drift under HOM-23 that
  had nothing to do with this wave — the generator reads the current source tree, and that count had gone stale since whatever
  wave last touched it).

Tested (`CFG_67_*`, extending the requirement wave 58 opened rather than a new one, since this is the same backlog item):
- `feature-dock/.../DockPanesW63SearchTest.kt` (next to the composables, like `DockOptionsW58Test` is for Profiles): renders
  `DockSettingsContent` and `AppGroupsContent` directly with `LocalPaneFlash` set to each new id in turn and asserts exactly one row
  lights, under that id, using the same `fetchSemanticsNodes()`/`PaneFlashed` check `DockOptionsW58Test` already uses for Profiles.
  A third case saves a real session and confirms the sessions list flashes too (the list is hidden until something exists).
- `app/.../SettingsPolishW63PanesTest.kt` (next to `SettingsPolishW58PanesTest` and `SettingsCoreW56Test`'s pattern of building a
  `SettingsIndex` from the real category functions): proves `desktopCategory()` declares all seven new entries, that each is found
  by a plausible synonym ("reorder" finds Edit dock, "remind me" finds Schedule an app, "tiled apps" finds App groups' own list),
  that each carries the id the pane draws with (`paneEntryId` matches the `SettingsRowMeta.PaneIds` constant), and one honest audit
  test that re-checks all five of wave 56's named panes are now declared somewhere (Themes by reference to the wave 58 test that
  already covers it; the rest by searching the real categories here).
- `WorkspacePagesW41Test` and `DockOptionsW58Test` (feature-dock) re-run targeted to confirm the new `Modifier.paneFlash(...)` calls
  on existing rows changed no existing behaviour (an extra modifier, not a new node) — both still fully green, 34 and 4 tests.

## Not done
- The dock's own switches and sliders (`DockOptionsBody`: style, position, mode, magnify, group shelf) are still not individually
  declared on this page — by decision above, not oversight: they belong to the dock's own bottom sheet's search, and duplicating
  them here was judged busywork, not a genuine gap. If the owner later wants the Settings search specifically (not the sheet) to
  find "dock style" by name, that is a further, separate call.
- The groups and sessions themselves (their names) are not searchable by name from Settings, matching the precedent Profiles set
  for its own list. If the owner wants "find a specific named group from Settings search" after all, that is the dynamic-entry
  shape (like Search providers), which would need the live group/session list threaded into `SettingsModel` from `HomeScreen.kt`
  (currently it collects `WorkspaceRepository` state for other reasons at `HomeScreen.kt:927`, so the data is one step away, not
  plumbed) — left as a clearly scoped follow-up rather than guessed at here.
- No device run: the flash is exercised only through Robolectric's semantics tree, as every other pane in this feature already is.
