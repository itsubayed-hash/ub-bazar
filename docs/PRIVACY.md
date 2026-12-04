# Privacy

* All personal data (lists, history, prices, favorites, catalog edits, reminders, settings) is stored only on the phone.
* No ads, no analytics, no trackers. The only permissions are notifications, boot-complete (to restore reminders)
  and internet (used only by Family Connect).
* **Family Connect is optional.** Only when you create or join a group are these sent to your own Firebase project:
  group name, your display name, chat messages, shopping requests (product, quantity, note, status) and an anonymous
  account id. Firestore rules allow only members of that group to read it.
* Push notifications contain the sender's display name and whether it was a message or a request. They never contain
  message text.
* Backups are files you save yourself. Settings -> Backup and restore -> Delete all data removes everything from
  the phone, including family data stored locally.
* Leaving a group removes the local copy. Group data on the server stays until the owner ends the group; the owner
  ending the group removes all memberships so nobody can read it any more.
