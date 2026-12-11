# PLAN: Ledger QOL ideas 1-7 (approved scope from PABLO, plan awaiting approval)

Branch: `claude/project-thread-onwybi`, one PR at the end. Scout digest: `.agent-notes/qol-digest.md` (never commit `.agent-notes/`).
Manager (Opus/Sonnet main model) only plans and coordinates. All hands-on work goes to fresh single-use subagents with an explicit model.
After every code change a haiku verifier runs `./gradlew testDebugUnitTest` (plus compile) and reports. Briefs pass paths, not contents.

## Tasks

| id | title | tier (reason) | risk | files | depends on | done when |
|----|-------|---------------|------|-------|-----------|-----------|
| T1 | Undo for category delete, reminder delete, group "Skip today" | sonnet (touches DB soft-delete/restore logic, design judgment) | normal | ui/CategoriesScreen.kt, ui/RemindersScreen.kt, ui/HomeScreen.kt, ui/Undo.kt (read), Repo/BudgetRepo restore helpers if needed | none | each of the 3 actions shows an Undo snackbar that restores the exact prior state; unit test for restore logic; tests pass |
| T2 | Cleanup: rename backup file prefix to `ledger-auto-`, remove dead `seedIfNeeded()` stubs | haiku (narrow, located, checkable) | normal, but keep the old `habit-tracker-auto-*` names matching the retention regex so existing backups still rotate | domain/Backups.kt, Repo.kt:601, RoutineRepo.kt:356, DayGroupsApp.kt:24-27, test/Stage3Test.kt | none | new backups use the new prefix, old ones are still recognized and pruned, stubs and their calls gone, tests updated and passing |
| T6 | CSV export and import (transactions; accounts/categories by name) | sonnet (data-import design, parsing edge cases) | **high** (imports modify user data; reviewer checks diff) | new domain/Csv.kt, ui/SettingsScreen.kt, ui/MainActivity.kt (file pickers), new test/CsvTest.kt | none | export produces valid CSV with escaping; import previews counts, asks before applying, rejects malformed rows without partial writes; round-trip test passes |
| T4 | Search (budget entries, routine products, alarm groups) | sonnet (UI + query design) | normal | ui/HomeScreen.kt, ui/BudgetScreen.kt, ui/RoutineScreen.kt, new util/Search.kt (pure matching fn), DAO query if needed, new test/SearchTest.kt | T1 (HomeScreen) | search field on each of the 3 lists filters live, case-insensitive; matching fn unit-tested |
| T5 | Recurring transactions (auto-post or one-tap post from reminders) | sonnet (schema + scheduling), tier already at floor | **high** (Room migration, background posting) | data/BudgetEntities.kt, data/BudgetDao.kt, data/Database.kt (version + migration), BudgetRepo.kt, alarm/MoneyDue.kt, ui/RemindersScreen.kt, domain/Budget.kt, new tests | T1 (RemindersScreen) | a reminder can be set recurring; due occurrences are created exactly once (no duplicates after restart/backup restore); migration tested; backup JSON includes the new fields and old backups still import |
| T7 | Bulk actions (multi-select delete/categorize on entries; bulk skip/delete on groups) | sonnet (cross-screen UI state) | normal | ui/BudgetScreen.kt, ui/HomeScreen.kt, ui/Components.kt, ui/Undo.kt | T4 (same screens) | long-press enters selection mode, action bar applies to all selected, one Undo restores all |
| T3 | Accessibility pass (content descriptions, headings, touch targets, TalkBack order) | sonnet (judgment across many screens) | normal | ui/*.kt, widget layouts | T7 (touches the same ui files, so last) | all icon buttons have descriptions, headings marked, no tap target under 48dp in touched files; no behavior change; tests pass |

Each task is followed by a haiku **verifier** (build + unit tests, short report). T5 and T6 (high risk) also get a sonnet **reviewer** on the diff before merge.

## Batches (no shared files within a batch)

- **Batch 1 (parallel):** T1, T2, T6
- **Batch 2 (parallel):** T4, T5 (T4 only edits the three list screens; T5 only RemindersScreen plus budget data layer)
- **Batch 3:** T7
- **Batch 4:** T3
- **Finish:** sonnet reviewer for T5 and T6, final full test run by a haiku verifier, one PR, recap.

## Failure ladder
Haiku fails -> Sonnet. Sonnet fails -> re-plan once. Then manager takes over. No loops. Any escalation is reported to PABLO.

## Status
All tasks T1-T7 done and verified: 136 unit tests pass, assembleDebug OK. T5/T6 reviewed (1 blocker + 2 should-fix fixed in a498cb6). Open: migration 10->11 never run on a device; contrast issues flagged (Muted on Raised 4.28, on GoldDim 3.54); CompactDayRow circles 36dp not enlarged.
