# Migration check (optional, needs a Kotlin compiler)

`Dump.kt` prints the SQL of `MigrationSql` (version 1 -> 2). `check.py` replays it with Python's sqlite3 on a
version-1 database and verifies: data survives, history is back-filled with exact numbers, the resulting schema
equals `Entities.kt` (columns, types, nullability, primary keys, indexes), and foreign-key cascades work.

The same migration is also tested on a real Android device in `MigrationTest` (androidTest).
