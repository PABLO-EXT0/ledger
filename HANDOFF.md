# Handoff: Ledger 1.4 (2026-12-22)

## Done
- One-day alarms (no group, delete themselves after their day).
- Backend review (1 critical, 8 high, the rest smaller) and fixes for alarms, saved data, money, routines, timers.
- Fresh release review: no blockers; its two small findings are fixed. 220 unit tests, lintDebug and release build passed before the version bump.
- versionName 1.4.

## Left
- Merge `claude/project-thread-0610hj` into `main` (if not already). Every push to `main` publishes a release
  (`.github/workflows/release.yml`), except README.md / icon.svg only changes.
- Confirm the latest release serves `latest.json` with versionName 1.4, then delete merged branches.
- Known and unfixed: a new time saved for a one-day alarm that arrives while the old one is still ringing is reported missed, not rung.

## Test
`gradle testDebugUnitTest lintDebug assembleRelease` (Android SDK 35, JDK 17+).

## Check on a real phone (nothing was run on a device)
Upgrade over 1.3 keeps data; reboot with PIN and let an alarm fire before unlocking; reboot across an alarm time;
two alarms in the same minute; an unanswered ringing alarm; clock/time zone change with a snooze or timer;
one-day alarm removed after midnight with the app closed; restore a 1.3 backup; choose a backup folder.

## Not here
Ledger redesign round two mockups are on branch `design/ledger-round-two` (not for release).
