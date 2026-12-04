# Architecture

UB Bazar is a single-module Android app (package `com.ub.bazar`): Kotlin, Jetpack Compose, Material 3, MVVM.

```
ui/          Compose screens + ViewModels (Home, List, Shopping Mode, Catalog, History, Settings, Family)
domain/      Pure Kotlin rules. No Android imports. Unit-tested on the JVM.
data/        Room entities/DAOs/database, repositories, DataStore settings
reminders/   WorkManager scheduler/worker, notification channels, action + boot receivers
family/      FamilyBackend interface, FamilyRepository (offline-first), sync worker glue
src/local/   BackendFactory -> UnavailableBackend (no cloud code at all)
src/family/  BackendFactory -> FirebaseBackend, FCM service
firebase/    firestore.rules (+ example config with placeholders)
worker/      Cloudflare Worker push relay (+ Node tests)
tools/       Resource/import checkers, migration check
```

## Key decisions

* **Money is an integer number of poisha** (`Long`); quantities are integer "milli" units (1000 = 1). No floating point
  is used for money. Display and parsing live in `domain/Money.kt`.
* **One poya** is stored as a configurable number of grams (default 250). For kilograms, milli-units equal grams.
* **Local first.** Everything personal (list, history, catalog, favorites, reminders, settings, backup) works with no
  account and no network. Family Connect is the only part that talks to a server.
* **Two build flavors.** `local` contains no Firebase code and needs no key. `family` adds Firebase (Auth, Firestore,
  FCM) and needs the owner's own `google-services.json`. Without it, the family build shows a setup screen instead of failing.
* **Database.** Room, version 2. `MigrationSql` holds the SQL for 1 -> 2 as plain Kotlin so it can also be replayed
  in tests (`tools/migration-check`) and on a device (`MigrationTest`). Finishing a shopping trip is one
  transaction that is safe to repeat (`completeAndStartNew`), so a double tap cannot create two history rows.
* **Reminders.** `ReminderPlan` (pure) decides what to do for each stored reminder: schedule, fire now (missed while
  the phone was off, up to 12 hours late), or skip. `ReminderScheduler` turns that into WorkManager one-time work.
  The schedule is rebuilt at app start, after reboot, app update and clock/zone changes. Recurring reminders always
  schedule only the next occurrence, so a long power-off never causes a burst of old notifications.
* **Sync engine** (`domain/Sync.kt`). Messages and requests are written to Room first with `syncState = PENDING`.
  `SyncEngine` pushes oldest first, using the local id as the cloud document id, so retries are idempotent. Being
  offline never consumes retry attempts. Pulls use a server-timestamp cursor and are de-duplicated by id. Request
  conflicts are last-writer-wins on `updatedAt`, with status rank as tie-break; the Firestore write also checks this
  inside a transaction. A phone that was removed from a group notices through the member list and wipes only the
  local family data.
* **Push.** FCM data-only messages sent by a small Cloudflare Worker (free plan) because Cloud Functions need a paid
  plan. The Worker verifies the caller's Firebase ID token, checks group membership with the service account,
  and sends `{kind, sender}` only. Message text never passes through the Worker. The service account is a Worker
  secret and never appears in the app.

## Data model (Room v2)

`shopping_sessions`, `shopping_items`, `shopping_history`, `product_catalog`, `favorite_items`, `price_history`,
`reminders`, `family_groups`, `family_members`, `chat_messages`, `shopping_requests`.
