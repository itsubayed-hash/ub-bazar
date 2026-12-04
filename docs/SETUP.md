# Setup

## A. Build the app (no account needed except GitHub)

The **local** build has every personal feature and needs nothing else. GitHub Actions builds it for you:

1. Upload the project (see README, "Upload from Termux").
2. Open `https://github.com/itsubayed-hash/ub-bazar/actions`, open the newest run, wait for the green tick.
3. Download the artifact `ub-bazar-debug-apk`, unzip, install `app-local-debug.apk`.

## B. Family Connect (optional, free tier only)

> **Stop rule:** every step below works on free plans with **no payment card**. If any page asks for a card or
> a paid plan, stop and do not continue; the rest of the app is unaffected.

### B1. Firebase (Spark / free plan)
1. https://console.firebase.google.com -> Add project (disable Google Analytics).
2. Build -> Authentication -> Get started -> Sign-in method -> enable **Anonymous**.
3. Build -> Firestore Database -> Create database -> production mode -> pick a region near you.
4. Firestore -> Rules tab -> paste the whole contents of `firebase/firestore.rules` -> Publish.
5. Project settings -> Add app -> Android -> package name `com.ub.bazar` -> download `google-services.json`.
   (`firebase/google-services.example.json` shows the shape; it contains placeholders only.)
6. GitHub repository -> Settings -> Secrets and variables -> Actions -> New repository secret:
   name `GOOGLE_SERVICES_JSON`, value = the full text of that file. **Never commit this file** (`.gitignore` blocks it).

### B2. Push relay (Cloudflare Workers, free plan)
1. Create a free Cloudflare account (no card).
2. Firebase console -> Project settings -> Service accounts -> Generate new private key. Keep the file private.
3. On a computer with Node 20+ (Termux also works): in the `worker` folder set `FIREBASE_PROJECT_ID` in
   `wrangler.toml`, then run `npx wrangler login`, `npx wrangler secret put SERVICE_ACCOUNT_JSON` (paste the key file text),
   and `npx wrangler deploy`. Delete the key file afterwards.
4. Google Cloud console (same project) -> enable **Firebase Cloud Messaging API** (free).
5. GitHub -> Settings -> Secrets and variables -> Actions -> Variables -> new variable `UB_PUSH_RELAY_URL` with the
   `https://...workers.dev` address printed by `wrangler deploy`.

### B3. Build and test
Run the workflow again. When the secret exists it also builds `app-family-debug.apk`.
Install it on **two real phones**, create a group on one, join with the code on the other, and test chat, a request,
the status changes, and push with the app closed. **Remote notifications are not considered working until you have
tested them on real devices.**

## C. Termux basics (Fish shell)
Copy the commands one line at a time; they avoid bash-only syntax.
