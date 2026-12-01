# UB Bazar

A personal and family shopping manager for Bangladesh. Kotlin, Jetpack Compose, Material 3, Room. Bangla by default, Taka (৳) currency, works offline.

**Status: Phase 1 of 5 written. Not yet compiled** (see "Build" below). Details of architecture and backend costs: [docs/PLAN.md](docs/PLAN.md).

## Phase 1: what is done

- Project setup: Gradle Kotlin DSL, version catalog, package `com.ub.bazar`, min SDK 26, compile SDK 35.
- Dark futuristic Material 3 theme (charcoal, navy, violet/blue), large Bangla type, 56dp buttons and checkboxes.
- Bottom navigation: হোম, বাজারের তালিকা, পরিবার, ইতিহাস (পরিবার and ইতিহাস show an honest "coming soon" screen).
- Home dashboard: greeting, Bangla date, progress bar, item counts, estimated cost, budget, spending, remaining budget or over-budget amount, Start Shopping and Add Item buttons.
- Shopping list: add, edit, delete, search, grouped by category, big checkbox, purchased section, live totals, finish shopping (saves the list, starts a new one).
- Item editor: name, categories (plus your own), quantity presets (১ পোয়া, আধা কেজি, ১–৪ কেজি, custom), 8 units, estimated and actual price, live total preview.
- Calculations (integer poisha): total estimated, purchased total, remaining estimated, item counts, budget remaining, over-budget, provisional (estimated) price marking, progress.
- Room database v1 with schema export; every change is saved immediately.
- Unit tests for money and totals (`CalculationsTest`).
- GitHub Actions workflow that runs tests and builds the debug APK.

## Not done yet (next phases)

- Phase 2: Shopping Mode, product catalog and Dinajpur seasonal suggestions, favorites and Quick Add, history screens, sort options, price history.
- Phase 3: reminders, settings (language, theme, custom units, configurable পোয়া size), backup and restore.
- Phase 4: Family Connect (login, groups, chat, requests, sync, push). Needs your approval of backend costs first.
- Phase 5: full testing, security review, polish.

Also pending from the Phase 1 list: custom units (Phase 3 with Settings), Home sections for reminder toggle, last shopping summary and favorites (they depend on Phases 2 and 3).

## Build (the owner's steps)

The APK is built by GitHub, not on the phone.

1. Create an empty repository on GitHub (for example `ub-bazar`).
2. In Termux, inside the project folder:

```bash
git init
git add .
git commit -m "UB Bazar Phase 1"
git branch -M main
git remote add origin https://github.com/YOUR_NAME/ub-bazar.git
git push -u origin main
```

3. On GitHub open the **Actions** tab, open the latest **Build debug APK** run.
4. If it is green, download the artifact **ub-bazar-debug-apk** (a zip), unzip it, and install `app-debug.apk` on the phone (allow "install unknown apps" for your file manager or browser).
5. If it is red, open the failed step, copy the error text, and send it back. Do not treat the build as working until it is green.

Local build (optional, needs JDK 17 and the Android SDK): `./gradlew :app:testDebugUnitTest :app:assembleDebug`

## How to check Phase 1 by hand

1. Add আলু, 2 কেজি, estimated price 30. The total preview shows ৳৬০.
2. Tick it. Spending shows ৳৬০ marked (আনুমানিক).
3. Edit it, set the actual price 35. Spending becomes ৳৭০.
4. Untick it. Spending returns to ৳০.
5. On Home set a budget of 50, tick the item. Home shows the over-budget amount in red.
6. Close and reopen the app. Everything is still there.
7. Tap কেনাকাটা শেষ করুন. The list is saved and a new empty list starts.
