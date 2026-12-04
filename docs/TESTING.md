# Testing

| Layer | How to run | Status when this was written |
|---|---|---|
| Pure rules, sync engine, backup codec, reminders (114 JUnit tests) | `./gradlew testLocalDebugUnitTest` | passed against the real Kotlin compiler in the authoring sandbox |
| Migration 1 -> 2 | `python3 tools/migration-check/check.py migration.sql` (see its README) | passed in the sandbox with sqlite3 |
| Push relay Worker (6 tests) | `node --test worker/relay.test.mjs` | passed in the sandbox |
| String resources (Bangla/English parity, placeholders) | `python3 tools/check_resources.py` | passed |
| Import sanity | `python3 tools/lint_kotlin.py` | passed |
| Room, repositories, migration on a real DB, Compose UI | `./gradlew connectedLocalDebugAndroidTest` (emulator) or the manual "device_tests" workflow | **not run yet** |
| Firestore security rules | Firebase emulator | **not run yet** |
| Push on real phones | manual | **not tested** |

The Android and Compose code could not be compiled where it was written, so the first GitHub Actions run is the
first real build. A red run means a compile error to fix, not a finished app.

## Manual checklist (two phones)
1. Add items, tick them, edit price, finish; history shows the trip; copy it; original unchanged.
2. Shopping Mode: tap, enter a price, undo from the snackbar.
3. Quick reminder 15 min; reboot the phone; the reminder still fires. Recurring reminder fires on selected days.
4. Backup, delete all data, restore.
5. Family: offline send, reconnect, message arrives once; request -> add to list -> buy -> status Purchased; remove member.
