# UB Bazar (ইউবি বাজার)

A Bangla-first Android shopping app for Bangladeshi households: shopping list with ৳ prices, Shopping Mode for the
market, editable catalog with seasonal suggestions, history and monthly summaries, reminders, backup/restore,
and optional Family Connect (chat + shopping requests).

Kotlin, Jetpack Compose, Material 3, MVVM, Room, DataStore, WorkManager. Min SDK 26, compile SDK 35.

> **Honest status:** the pure logic (114 JUnit tests), the Worker (6 tests), the migration SQL and the resource
> checks were run and pass. The Android/Compose/Firebase code has **not been compiled yet**; the first GitHub Actions
> run is the first real build. See `docs/TESTING.md` and `docs/KNOWN_LIMITATIONS.md`.

## Build flavors
* `local` - everything personal; no account, no keys. **Start here.**
* `family` - adds Family Connect (needs your own free Firebase project; see `docs/SETUP.md`).

## Upload from Termux (Fish shell: one line at a time)

First time only:

    pkg install -y git gh unzip

Unzip the project and upload (change the zip name if yours differs):

    cd ~
    unzip -o ub-bazar-final.zip
    cd ub-bazar
    bash termux-upload.sh

The script logs you in to GitHub (browser), pulls the existing `main` branch of `itsubayed-hash/ub-bazar`,
copies the project over it and pushes one commit. It never force-pushes.

Then open `https://github.com/itsubayed-hash/ub-bazar/actions`, wait for the green tick, download the artifact
`ub-bazar-debug-apk` and install `app-local-debug.apk` (allow "install unknown apps" once).

If the run is red, open it, copy the error lines and send them to Claude.

## Checks you can run
    python3 tools/check_resources.py
    python3 tools/lint_kotlin.py
    node --test worker/relay.test.mjs
    ./gradlew testLocalDebugUnitTest

## Documents
`docs/ARCHITECTURE.md`, `docs/SETUP.md`, `docs/PRIVACY.md`, `docs/TESTING.md`, `docs/KNOWN_LIMITATIONS.md`.

## Secrets
Nothing secret is in this repository. `google-services.json` and service-account keys are git-ignored; the example
file contains placeholders only.
