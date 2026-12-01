# UB Bazar

A personal and family shopping manager for Bangladesh. Kotlin, Jetpack Compose, Material 3, Room. Bangla by default, Taka (৳) currency, works offline.

**Status: Phase 1 code is complete. Unit tests for the calculation logic pass. The Android app itself has not been built yet; the first GitHub Actions run is its first real build.** Details of architecture and backend costs: [docs/PLAN.md](docs/PLAN.md).

## Phase 1: what is in the app

- Project setup: Gradle Kotlin DSL, version catalog, Gradle wrapper (8.14.3), package `com.ub.bazar`, min SDK 26, compile SDK 35, Android Studio compatible.
- Dark futuristic Material 3 theme (charcoal, navy, violet/blue), large Bangla type, 56dp buttons and checkboxes. The Bangla font is the phone's own system font.
- Four bottom tabs: হোম, বাজারের তালিকা, পরিবার, ইতিহাস. The পরিবার and ইতিহাস tabs only show a "coming soon" message; they have no features yet.
- Home dashboard: greeting, Bangla date, progress bar, item counts, estimated cost, budget (editable), spending, remaining budget or over-budget amount in red, last finished shopping summary, Start Shopping and Add Item buttons.
- Shopping list: add, edit, delete, search by name (Bangla or English), sort (category, name, price), grouped by category, large checkbox, separate purchased section, live totals, finish shopping (saves the list, starts a new empty one).
- Item editor: name, categories (plus your own), quantity presets (১ পোয়া, আধা কেজি, ১ to ৪ কেজি) or your own amount, 8 units plus your own unit, estimated price, actual price (when editing), live total preview. Medicine is an English category.
- Calculations in whole poisha (no rounding errors): total estimated, purchased total, remaining estimated, item counts, budget remaining, over-budget, estimated price used (and marked "(আনুমানিক)") when no actual price is entered, progress.
- Room database v1 (schema exported); every change is saved immediately.
- Unit tests: 25 tests for money, quantities, totals, search, sorting and grouping.
- GitHub Actions workflow: runs the tests and builds the debug APK.

## Not in Phase 1 (nothing here is faked)

- Only one active list at a time. Finished lists are saved in the database, but there is no history screen yet (Phase 2).
- Shopping Mode, product catalog with seasonal suggestions, favorites and Quick Add, price history: Phase 2.
- Reminders and the Home reminder toggle, Settings, backup and restore, the configurable পোয়া size (fixed at 250 g for now): Phase 3.
- Family Connect (login, chat, requests, sync, push notifications): Phase 4. Needs your approval of backend costs first.
- Full testing and security review: Phase 5.

## Build and install (beginner steps)

The APK is built by GitHub, not on the phone. Repository: https://github.com/itsubayed-hash/ub-bazar

### 1. Extract and upload from Termux (copy-paste)

Save `ub-bazar-phase1-final.zip` to your phone's Downloads folder first. If you have an older `ub-bazar` folder from an earlier zip, delete it first so nothing is mixed up.

```bash
termux-setup-storage
pkg install -y unzip
cd ~
rm -rf ~/ub-bazar
unzip -o ~/storage/downloads/ub-bazar-phase1-final.zip
cd ~/ub-bazar
ls -a
bash termux-upload.sh
```

`ls -a` should show `.github`, `gradlew`, `termux-upload.sh`, `app`, `docs`, `README.md`. The folder is `~/ub-bazar` (not `~/ub-bazar/ub-bazar`).

The script installs git and `gh`, asks you to log in to GitHub once (choose GitHub.com, HTTPS, "Login with a web browser"), creates the public repository `itsubayed-hash/ub-bazar`, and uploads everything. Uploading starts the build by itself.

### 2. Download the APK

1. Open https://github.com/itsubayed-hash/ub-bazar/actions and click the newest **Build debug APK** run.
2. Wait for the green tick (about 5 to 10 minutes). When it is green, scroll down to **Artifacts** and tap **ub-bazar-debug-apk**. It downloads as a zip.
3. Unzip it and open `app-debug.apk`.

### 3. Install

Android will ask you to allow "Install unknown apps" for the app you opened the file from (browser or file manager). Allow it, then tap Install. A debug APK is not from the Play Store; that warning is normal.

### If the build is red

Open the failed step, copy the error text, and send it to Claude. A red build means the app is not verified yet.

Local build (optional, needs JDK 17 and the Android SDK): `./gradlew :app:testDebugUnitTest :app:assembleDebug`

## Verification status (honest)

Verified by really running them (Kotlin 2.0.21 compiler and JUnit 4.13.2, on the pure-Kotlin code in `domain/` and `data/Entities.kt`):
- This code compiles with warnings treated as errors.
- All 25 unit tests pass.

Checked statically only (no compiler available for them here): string resources, imports, brace balance, Gradle version-catalog aliases, XML, workflow YAML and the shell script syntax.

**Not verified:** compiling the Android parts (Compose screens, Room, ViewModel), building the APK, and running the app on a phone. Network access to Google and Maven servers was blocked while this was prepared, so the first GitHub Actions run is the first real build. If it is red, copy the error and send it back.

## How to check Phase 1 by hand

1. Add আলু, 2 কেজি, estimated price 30. The total preview shows ৳৬০.
2. Tick it. Spending shows ৳৬০ marked (আনুমানিক).
3. Edit it, set the actual price 35. Spending becomes ৳৭০.
4. Untick it. Spending returns to ৳০.
5. On Home set a budget of 50, tick the item. Home shows the over-budget amount in red.
6. Close and reopen the app. Everything is still there.
7. Tap কেনাকাটা শেষ করুন. The list is saved and a new empty list starts.
