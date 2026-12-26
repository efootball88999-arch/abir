#!/usr/bin/env bash
set -euo pipefail

PROJECT_ID="gen-lang-client-0972558167"
REQUIRED_APIS=(
  "cloudfunctions.googleapis.com"
  "cloudscheduler.googleapis.com"
  "cloudbuild.googleapis.com"
  "artifactregistry.googleapis.com"
  "run.googleapis.com"
  "eventarc.googleapis.com"
  "firestore.googleapis.com"
  "pubsub.googleapis.com"
)

echo "==> Checking Node.js & npm..."
command -v node >/dev/null 2>&1 || { echo "ERROR: Node.js 20+ is required."; exit 1; }
command -v npm >/dev/null 2>&1 || { echo "ERROR: npm is required."; exit 1; }
NODE_MAJOR="$(node -p 'process.versions.node.split(".")[0]')"
if [ "$NODE_MAJOR" -lt 20 ]; then
  echo "ERROR: Node.js 20 or newer is required (found $(node -v))."
  exit 1
fi

echo "==> Validating Cloud Functions syntax & config JSON..."
node --check functions/index.js
node -e '["firebase.json",".firebaserc","firestore.indexes.json","functions/package.json"].forEach(f=>JSON.parse(require("fs").readFileSync(f,"utf8")))'

echo "==> Checking Firebase authentication..."
if ! npx --yes firebase-tools projects:list >/dev/null 2>&1; then
  echo "ERROR: Firebase CLI is not authenticated. Run:"
  echo "  npx firebase-tools login"
  exit 1
fi

if command -v gcloud >/dev/null 2>&1; then
  echo "==> Enabling required Google Cloud APIs on $PROJECT_ID (if needed)..."
  gcloud services enable "${REQUIRED_APIS[@]}" --project "$PROJECT_ID" || {
    echo "WARNING: Could not auto-enable APIs via gcloud. Ensure Blaze billing is active and enable them in Cloud Console."
  }
else
  echo "==> Note: gcloud not found; skipping automatic API enablement."
  echo "    If deploy prompts for APIs or fails with 403, ensure Blaze billing is active and enable:"
  echo "    ${REQUIRED_APIS[*]}"
fi

echo "==> Installing Cloud Functions dependencies..."
npm --prefix functions install

echo "==> Deploying Firestore Rules, Indexes, and Cloud Functions to $PROJECT_ID..."
npx --yes firebase-tools deploy \
  --project "$PROJECT_ID" \
  --only firestore:rules,firestore:indexes,functions

echo "==> Done! Scheduled Auto Send (processScheduledMessages) and Server Auto Reply (processServerAutoReply) are deployed to $PROJECT_ID."
