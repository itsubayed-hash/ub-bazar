#!/data/data/com.termux/files/usr/bin/bash
# One-step upload of UB Bazar to GitHub from Termux.
# Run it from inside the project folder:  bash termux-upload.sh
set -e

OWNER="itsubayed-hash"
REPO="ub-bazar"

echo "1/4  Installing git and GitHub CLI (skipped if already installed)..."
pkg install -y git gh

echo "2/4  Checking GitHub login..."
if ! gh auth status >/dev/null 2>&1; then
  echo "Log in now. Choose: GitHub.com -> HTTPS -> Yes -> Login with a web browser."
  gh auth login
fi

echo "3/4  Saving the project with git..."
git config user.name >/dev/null 2>&1 || git config user.name "$OWNER"
git config user.email >/dev/null 2>&1 || git config user.email "$OWNER@users.noreply.github.com"
[ -d .git ] || git init -b main
chmod +x gradlew
git add .
git commit -m "UB Bazar Phase 1" || echo "(nothing new to save)"
git branch -M main

echo "4/4  Creating the GitHub repository and uploading..."
if gh repo view "$OWNER/$REPO" >/dev/null 2>&1; then
  git remote get-url origin >/dev/null 2>&1 || git remote add origin "https://github.com/$OWNER/$REPO.git"
  git push -u origin main
else
  gh repo create "$OWNER/$REPO" --public --source=. --remote=origin --push
fi

echo
echo "Done. Build page: https://github.com/$OWNER/$REPO/actions"
echo "Wait for the green tick (about 5-10 minutes), open the run, and download 'ub-bazar-debug-apk'."
