# Known limitations

* **Not yet verified by a build.** Android/Compose/Room/WorkManager/Firebase code has never been compiled or run
  by the author's tools. Expect to fix compile errors on the first CI runs.
* **Push notifications are untested** on real devices. Without the relay, chat and requests still sync when the
  app is opened or refreshed.
* **Firestore rules are untested** against the emulator.
* Reminders use WorkManager, which Android may delay by a few minutes (Doze, battery saver). They are not exact alarms.
* Some phones (Xiaomi, Oppo, etc.) stop background work of apps; allow "autostart/unrestricted battery" for UB Bazar.
* Bangla digits are used in Bangla mode; the CSV export uses plain digits on purpose.
* The built-in catalog has no market prices on purpose; prices are whatever you enter.
* Owner leaving a family group ends the group for everyone; ownership transfer is not implemented. Old messages
  of an ended group stay on the server, unreadable (no client can delete a whole collection).
* Chat has no images, read receipts, editing or deleting of messages.
* Debug APKs only; no release signing is configured.
