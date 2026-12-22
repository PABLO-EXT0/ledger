# Handoff: Ledger 2.0, the Dots look (2026-12-22)

## Done
- New look: one wall of small lights behind the start screen writes the four numbers and reacts to touch.
  `ui/DotField.kt` is the grid and its drawing, `ui/DotWall.kt` the composables (`DotNumber`, `DotStrip`, `DotHero`,
  `DotText`, `DotRinging`). Colours and type are in `ui/theme/Theme.kt`; the app is dark at all hours.
- Open pages have a bar at the bottom (All and the four areas) instead of three small cards.
- Ringing screen, widgets' colours and the launcher icon match. The font is Sofia Sans (OFL, in `docs/licenses`).
- The wall draws every frame only while something moves; it slows down after 1 s and again after 20 s without a touch.
- versionName 2.0. Every push to `main` publishes a release (`.github/workflows/release.yml`), except README.md / icon.svg only changes.

## Left
- Known and unfixed: a new time saved for a one-day alarm that arrives while the old one is still ringing is reported missed, not rung.

## Test
`gradle testDebugUnitTest lintDebug assembleRelease` (Android SDK 35, JDK 17+).

## Check on a real phone (nothing was run on a device)
The dots while scrolling and touching: smooth, and light on the battery; upgrade over 1.4 keeps data; reboot with PIN and let an alarm fire before unlocking; reboot across an alarm time;
two alarms in the same minute; swipe a ringing alarm's notification away, then open the app: the ringing screen covers everything; an unanswered ringing alarm; clock/time zone change with a snooze or timer;
one-day alarm removed after midnight with the app closed; restore a 1.3 backup; choose a backup folder.

## Not here
Ledger redesign round two mockups are on branch `design/ledger-round-two` (not for release).
