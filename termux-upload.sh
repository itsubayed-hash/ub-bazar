#!/data/data/com.termux/files/usr/bin/bash
# Uploads (or updates) UB Bazar on GitHub from Termux.
# Works for a brand-new repository AND for one that already exists:
# it downloads the repository, copies this project over it, and pushes one new commit.
# Run it from inside the unzipped project folder:  bash termux-upload.sh
set -e

OWNER="${UB_OWNER:-itsubayed-hash}"
REPO="${UB_REPO:-ub-bazar}"
SRC="$(cd "$(dirname "$0")" && pwd)"
WORK="${UB_WORK:-$HOME/ub-bazar-upload}"

echo "1/5  Installing tools (skipped if already installed)..."
if [ -z "$UB_SKIP_PKG" ]; then pkg install -y git gh; fi

echo "2/5  Checking GitHub login..."
if [ -z "$UB_LOCAL_REMOTE" ]; then
  if ! gh auth status >/dev/null 2>&1; then
    echo "Log in now. Choose: GitHub.com -> HTTPS -> Yes -> Login with a web browser."
    gh auth login
  fi
  gh auth setup-git
fi

echo "3/5  Getting the repository..."
rm -rf "$WORK"
if [ -n "$UB_LOCAL_REMOTE" ]; then
  git clone "$UB_LOCAL_REMOTE" "$WORK"
else
  gh repo view "$OWNER/$REPO" >/dev/null 2>&1 || gh repo create "$OWNER/$REPO" --private
  gh repo clone "$OWNER/$REPO" "$WORK"
fi

# Always build on the existing "main" branch when GitHub already has one, so history stays in one line.
git -C "$WORK" fetch origin >/dev/null 2>&1 || true
if git -C "$WORK" show-ref --verify --quiet refs/remotes/origin/main; then
  git -C "$WORK" checkout -B main origin/main >/dev/null 2>&1
fi

echo "4/5  Copying the project into it..."
find "$WORK" -mindepth 1 -maxdepth 1 ! -name .git -exec rm -rf {} +
( cd "$SRC" && tar -cf - --exclude=.git --exclude=.gradle --exclude=build --exclude=local.properties --exclude=node_modules . ) \
  | ( cd "$WORK" && tar -xf - )
cd "$WORK"
chmod +x gradlew
git config user.name  >/dev/null 2>&1 || git config user.name  "$OWNER"
git config user.email >/dev/null 2>&1 || git config user.email "$OWNER@users.noreply.github.com"
git checkout -B main >/dev/null 2>&1 || true  # no-op when already on main
git add -A

echo "5/5  Uploading..."
if git diff --cached --quiet; then
  echo "Nothing changed; the repository already has this version."
else
  git commit -q -m "UB Bazar: complete app (phases 1-5)"
  git push -u origin main
fi

echo
echo "Done. Build page: https://github.com/$OWNER/$REPO/actions"
echo "Wait for the green tick (about 5-10 minutes), open the run, and download 'ub-bazar-debug-apk'."
echo "If it is red, copy the error text and send it to Claude."
