<p align="center"><img src="icon.svg" width="96" alt="Ledger icon"></p>

# Ledger

An Android app that keeps per-day group alarms, a routine logger, a budget tracker and timers in one place.

- **Group alarms**: alarms belong to a group (e.g. "Thursday Home Early"); one switch turns the whole group on or off.
- **Place alarms**: a one-time alarm that rings when you get near a chosen place, with a history and starred places.
- **Routine logger**, **budget tracker** (accounts, categories, budget alerts, money-due reminders) and **timers**.
- Reminders, home-screen widgets, trash with undo, and a daily automatic backup to a folder you pick.

Kotlin, Jetpack Compose, Room. No accounts, no ads. The network is used for the update check, and for the map and place search while a place alarm is being set
(OpenStreetMap; map pieces once seen are kept on the phone). Alarms ring without internet.

## Install

Needs Android 8.0 (API 26) or newer.

1. Download `Ledger-android.apk` from the [latest release](https://github.com/PABLO-EXT0/ledger/releases/latest).
2. Open it on your phone and allow "install unknown apps" for your browser/file manager when asked.
3. Optional: check it against `SHA256SUMS` (`sha256sum -c SHA256SUMS`).

Updating: on open (at most once a day) and from Settings > Check for updates, the app reads the release feed, [`latest.json`](https://github.com/PABLO-EXT0/ledger/releases/latest/download/latest.json) (version, download URL, SHA-256). If a newer build exists it downloads it to the cache, checks the SHA-256, and shows "Update ready". Install hands the file to Android's own installer, which asks you to confirm; nothing installs silently. Failures are silent. Updates keep your data and alarms because every release is signed with the same key. Build numbers are the workflow run number + 100.

## Permissions

| Permission | Why |
|---|---|
| Internet | the update check and download |
| Install unknown apps | lets the app hand its downloaded update to the installer (Android asks the first time) |
| Notifications | alarm, timer, reminder and backup-failure notices |
| Exact alarms / full-screen intent | alarms fire on time and can ring over the lock screen |
| Foreground service (media playback), wake lock, vibrate | ring the alarm sound |
| Run at boot | re-schedule alarms after a restart |
| Ignore battery optimisation | stop the system delaying alarms |

## Data

Everything is stored on the phone in the app's local database. Nothing is uploaded. Android cloud backup is off. The automatic backup writes a JSON export to a folder you choose.

## Building

Pushing to `main` runs `.github/workflows/release.yml`: tests, release build, signing with the maintainer's key (kept in repo secrets), and a new GitHub release with `Ledger-android.apk`, `SHA256SUMS` and `latest.json`. Local `gradle assembleRelease` without the key falls back to the debug key.

## License

GPL-3.0-only, see [LICENSE](LICENSE).

Font licenses are in [docs/licenses](docs/licenses).
