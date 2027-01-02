# Handoff: Ledger 4.2 (2027-01-02)

## 4.2: Place (GPS) alarms
- One-time alarms that ring before arriving at a place (100 m, 300 m, 1 km, 3 km). Listed under "Just for the day";
  added from the one-day alarm sheet ("Ring at a place instead"). Used and switched-off ones stay as history under
  "Places", with Set and a star; 20 unstarred are kept.
- `domain/PlaceAlarms.kt` (rules), `alarm/PlaceStore.kt` (own preferences, in backups as `places`, no database change),
  `alarm/PlaceService.kt` (location foreground service with the platform LocationManager, no Google Play services).
  Arriving arms a normal exact alarm 0.5 s ahead, so ringing, snooze and stop are the usual ones.
- Warns with a sound when location is off or the signal is lost; an exact alarm re-checks if no position comes in.
- After a restart or update the watching only comes back by itself with location "Allow all the time".
- `ui/PlaceScreen.kt`, `ui/MapView.kt`: own small OpenStreetMap view, tiles kept in `files/maps` (80 MB), turned dark as they are read (`Tiles.night`).
  Keep the "© OpenStreetMap" line and the User-Agent (their usage rules).
- Not tried on a phone: battery use, GPS indoors and underground, vivo killing the service.

## 4.1: Sand lags less
- Every moving piece of sand has a layer of its own, and resting numbers are kept as pictures (`CompositingStrategy.Offscreen`),
  so one thing moving no longer draws every grain on the screen again. Keep that when adding sand drawing.
- The bed never shifts sand out of its floor any more: a day is shrunk to fit, and a full column spills sideways. Swiping loses nothing.
- Measured on a cloud emulator without a GPU only (median frame 3.9 s before, 1.5 s after); not on a phone.

## 4.0: Sand
- A third look, Sand, and the one the app now starts in (a new stored key, `look`). Settings, Look: Sand or Classic. Jelly stays put away.
- Sand is Classic's native pages with its own drawing on top, so every function is the same code. It is in `ui/sand/`:
  numbers of grains (`SandNumber`), the bed on the start screen (`SandBed`), the ground (`SandGround`), jars (`JarsScreen`),
  ringing storm (`SandStorm`), hourglass, little pictures (`SandShapes`).
- The routine streak (`Routine.streak`, from the stored history) is on the start screen and with the jars.
- Jars: routine and spending come from the database; alarm rings and finished timers are counted from 4.0 on in their own
  preferences (`alarm/RangLog.kt`, in backups as `rang`). No database change.
- Alarm scheduling, sound, snooze and stop are unchanged; the ringing screen is Classic's with other pictures behind it.
- Animations rest when nothing moves; with animations off or battery saver on everything appears in place.
- Not done from the mockup: hourglass drag and tap gestures, grains flying from keys, wind, the bed's own rim digging on other pages.
- Widgets, app icon and notification icon are unchanged.
- Checked: tests, lint, Robolectric pictures upright and sideways, and an Android 11 software emulator (update from 3.9 kept
  the data; a real alarm). Not tried on a phone: smoothness and battery are not measured.

## 3.9
- Start screen: a running or paused timer has Cancel next to Pause/Resume (an X where the screen is short), with Undo, as on
  the timer page. The same 0.6 s guard keeps a double tap on it from starting or canceling another timer. Not tried on a phone.

## 3.8
- Jelly is put away for now (owner's ask; it comes back later to be improved). The app always starts in Classic, also where
  Jelly was chosen; Settings has no Theme picker; splash screen and widget defaults are Classic. The icon is unchanged.
- The Jelly code is all still here and its tests run. To bring it back: read the stored choice again in `Look.load`, and
  restore the picker (`SettingsScreen`, `setLook`), the manifest theme and the two widget `initialLayout`s. The last
  release with Jelly is tag `v3.7.122`.
- The start screen has the eye next to Spend: it hides or shows the amounts, the same remembered choice as on the money page.
- Gone with Jelly: the start screen swipes, the gel you can poke and pull, its sounds, and hold the number to melt it (Classic has
  "Hold to stop"). Snooze stays on top, hold to stop at the bottom. Not tried on a phone.

## 3.7
- Ringing screen, both looks: the snooze button is at the top, "Hold to stop" at the bottom (owner's ask, after snoozing by mistake).
  The number and words in between do nothing when touched. Alarm logic is unchanged.
- Checked with `RingTouchTest` and Robolectric pictures, upright and sideways. Not tried on a phone.

## 3.6
- The alarm groups are listed by the day each runs next, today first, under day headlines (`Schedule.daysAway`). A group for several
  days appears once. Within a day the saved order holds; Classic's Reorder shows that flat order, and its "By day" is unchanged.
- Display only: nothing saved or scheduled changes. Checked with tests, lint, Robolectric (Classic) and the page in desktop
  Chromium (Jelly) at 412x915 and 360x800. Not tried on a phone.

## 3.5
- The alarms page starts with this week (Monday first). Today sits in a ring of jelly (`alarms.js`, `week`); in Classic and on
  the native pages in an outlined ring (`WeekStrip` in `AlarmsScreen.kt`). The day of the next alarm, when it is another day of
  this week, has a thin ring.
- Every notification now has the Jelly clock as its status bar icon; money, timer and backup notices had their own marks.
- Alarm scheduling and ringing logic were not touched. Checked with tests, lint, Robolectric pictures and the page in desktop
  Chromium at 412x915 and 360x640. Not tried on a phone.

## 3.4
- A Transfer button on the money screens (Jelly `money.js`, and `MoneyScreen.kt` for Classic and the native fallback). It opens the entry page
  as a transfer (route `transfer`), with From and To filled in and changeable. With one account it says a second is needed and opens Accounts.
- "Move" is now called "Transfer" everywhere on screen.
- Checked with tests, lint, Robolectric pictures and the page in desktop Chromium. Not tried on a phone.
- `JellyActionsTest.groupsAndTheirAlarmsSwitch` fails when run close to midnight (it failed at 23:4x UTC and passed with TZ=Asia/Tokyo).

## 3.3
- Dark at all times (the owner's rule for every app: no light look anywhere). Jelly uses what were its night colours at every hour; the morning, day and
  evening colours, `Part`, and their digit pictures are gone. Do not add a light look back.
- Classic: the hold-to-stop button, picked choices, filled day marks and the undo bar are no longer white.
- From Android 12 the start-up screen shows the gel figure on the dark ground, without the icon's light disc. The launcher icon is unchanged.
- Alarm scheduling and ringing logic were not touched. Not tried on a phone or emulator.

## 3.2
- Start screen: the left and right swipes also work on the words and buttons in the middle, at the same height as the swipe up
  (`home.js`). Nothing moved. Classic never had these swipes and is unchanged.
- Checked with simulated touches in Chromium at 412x915 and 360x640, not on a phone.

## 3.1
- Gel numbers are no longer drawn taller than their design (they were stretched 1.16 to 1.35 times in the web pages and 1.22 to
  1.28 times in the native pictures, which showed on tall narrow phones). Only the timer still stretches, while it is pulled.
- Start screen: swipe up also works on the words and buttons in the middle (`home.js`), not only on the number; nothing moved.
  Checked with simulated touches in Chromium at 360x800, 412x915 and 360x640, not on a phone.
- Settings, Theme: Jelly (default) or Classic, the look of 2.0.2 on today's data and rules. The choice is in device-protected
  storage (`ui/theme/Look.kt`), so ringing before the first unlock can read it. Classic uses no web view. The backup does not carry it.
- New icon, Jelly clock: launcher (with a one-colour version for themed icons), notification and tile mark, start screen, `icon.svg`.
- Not tried on any phone or emulator: checked with tests, Robolectric pictures and the pages in desktop Chromium.
- On a real phone, check: the numbers, both themes (switching, ringing locked, after a reboot before unlock), the icon.

## 3.0 (2026-12-24)
- New look: the numbers are soft gel that can be poked, pulled and swiped. The start screen and the four areas are web pages in
  the app (`app/src/main/assets/jelly/`, drawn with WebGL) in one `WebView` that never uses the network.
- Kotlin keeps all data and rules. `ui/jelly/JellyHost.kt` holds the web view and the bridge (`LedgerApp` in the page),
  `JellySnapshot.kt` what the page is told, `JellyActions.kt` what it may do, `JellyScreen.kt` puts it on the screen.
- Ringing, settings and all editing pages are native, in the same gel (`ui/Gel.kt`, `GelFigure.kt`, `Hero.kt`). The full native
  pages of the four areas are behind All options. They also take over, with the native `StackScreen`, when the phone's WebView
  is missing, older than Chrome 80, or keeps failing.
- To stop an alarm, hold the number until it melts. The button at the bottom snoozes.
- The colours changed with the hour until 3.3; they are now always the night ones. The font is Google Sans Flex (OFL, in `docs/licenses`).
- `design/jelly-dev/` runs the pages in a desktop browser with made-up data; `design/alive/` has the three mockups it was picked from.
- Every push to `main` publishes a release (`.github/workflows/release.yml`), except README.md / icon.svg only changes.

Fixed after that (still 3.0):
- A time set in the web editor turns "Rings after midnight" off when it goes back over midnight (`Schedule.retime`). It never turns it
  on, and the web editor neither shows it nor has a switch for it; the native editor does.
- A second tap within 0.6 s on Skip once, Done or Bought does nothing.
- Pausing or resuming a timer from the web screens keeps no undo, so a notice's Undo takes back what it names.
- Alarms are armed before a web action is answered; widgets, tile and notices still follow.

## 2.0.2 (2026-12-24)
- Opening the app while something rings now opens `RingActivity` instead of drawing the ringing screen in a dialog. On the
  user's phone (vivo, Android 16) the dialog was as tall as the screen but started below the status bar.
- Not confirmed on a real phone.

## 2.0.1 (2026-12-23)
- Skipped list: skipped alarms are shown and can be restored with Bring back.
- Fixes to skip, widgets and screen refresh, so a skipped or passed alarm no longer lingers as the next one.
- Not confirmed on a real phone: whether this covers the user's 4:50 case.

## Left
- Known and unfixed: a new time saved for a one-day alarm that arrives while the old one is still ringing is reported missed, not rung.

## Test
`gradle testDebugUnitTest lintDebug assembleRelease` (Android SDK 35, JDK 17+).
Double taps in the web pages: `node --test design/jelly-dev/taps.test.js` (not run by CI).

## Check on a real phone (3.0 ran on emulators only: Android 14, and Android 10 with the native fallback)
The gel while touching and scrolling: smooth, and light on the battery; vibration; typing with the real keyboard; TalkBack; hold to stop and snooze on the lock screen; upgrade over 2.0 keeps data; reboot with PIN and let an alarm fire before unlocking; reboot across an alarm time;
two alarms in the same minute; swipe a ringing alarm's notification away, then open the app: the whole ringing screen shows, and back goes to the home screen; an unanswered ringing alarm; clock/time zone change with a snooze or timer;
one-day alarm removed after midnight with the app closed; restore a 1.3 backup; choose a backup folder.

## Not here
Ledger redesign round two mockups are on branch `design/ledger-round-two` (not for release).
