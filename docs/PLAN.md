# UB Bazar: Technical Plan and Backend Costs

## 1. Architecture (simple on purpose)

```
UI (Jetpack Compose, Material 3, Bangla)
  |  state / events
ViewModel (MVVM)           -> exposes one StateFlow<MainUi>
  |
Repository                 -> the only thing the ViewModel talks to
  |
Room database (local)      -> source of truth, works with no internet
  |  (Phase 4 only)
Sync layer (separate)      -> queue of pending changes -> Firestore
```

- Packages: `data` (Room), `domain` (money, totals, units, no Android code, fully unit-tested), `ui` (screens).
- Money is stored as integer poisha; quantities as integer "milli" units. No Float or Double for money.
- Local-first: every screen reads from Room. The cloud (Phase 4) only copies data; it never blocks the app.
- No dependency-injection library (Hilt). The `Application` class creates the database once. Fewer moving parts for a beginner.
- Database migrations are always written; destructive resets are never used.

## 2. Backend choice for Family Connect (Phase 4)

| Need | Recommended | Cost |
|---|---|---|
| Login | Firebase Authentication (email/password or anonymous + display name) | Free on the Spark plan. Phone/SMS login has a limited free quota and extra cost beyond it, so avoid it. |
| Shared data and chat | Cloud Firestore with strict security rules | Free quota on Spark (about 20,000 writes and 50,000 reads per day per project; check the Firestore page for storage). Exceeding a quota stops that product until the month ends; it does not bill you on Spark. |
| Push notifications | Firebase Cloud Messaging (FCM) | Free, no limit stated on either plan. |
| Sending the push securely | Needs server-side code (see below) | **This is the part that is not free by default.** |

### The one real cost issue: sending push notifications

FCM needs a server credential to send a push to *another* person's phone. That credential must never be in the APK. So a small server is required to send pushes when a chat message arrives. Options:

1. **Firebase Cloud Functions.** The cleanest option, but Cloud Functions needs the **Blaze (pay-as-you-go) plan**, which requires a billing account with a payment card. Family-sized usage is normally inside the monthly free allowance, but billing is enabled and budget alerts do not cap spending. **Needs your approval.**
2. **Free alternative: a small Cloudflare Worker** (free plan, no card in most cases) that holds the FCM credential as a secret, checks the sender's Firebase login token, and sends the push. Free, but it is a second service to set up. **Needs your approval.**
3. **No server (not real push).** Messages arrive through Firestore only while the app is running or recently active. This does not meet your requirement "notification while the app is closed", so I do not recommend it.

Recommendation: decide before Phase 4. If you have a card and are comfortable with Blaze, choose option 1. If not, choose option 2. Nothing is built or billed before you decide.

Source for plan rules: [Firebase pricing plans](https://firebase.google.com/docs/projects/billing/firebase-pricing-plans). Re-check limits there before Phase 4; they can change.

## 3. What needs the owner's action

| When | Action |
|---|---|
| Now | Create a GitHub repository and push this project (see README). Download the APK from the Actions tab. |
| Phase 4 | Create a Firebase project, add the Android app `com.ub.bazar`, download `google-services.json` (it is git-ignored on purpose), and choose the push option above. |

## 4. Known limits of Phase 1

- The code was written and statically checked, but it has **not been compiled yet**: the workspace used for this work cannot reach the Google/Maven servers. The first GitHub Actions run is the real build test. If it fails, send me the log and I will fix it.
- The Bangla font is the phone's own system font (Noto Sans Bengali on almost all modern Android phones). A bundled font can be added later if some device renders poorly.
