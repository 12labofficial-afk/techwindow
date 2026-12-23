#!/usr/bin/env bash
# Publishes a new in-app update for the Tech Window Academy Android app.
# No Play Store involved: this uploads the signed release APK straight to the
# project's Supabase Storage and updates version.json, which every installed
# copy of the app polls on launch (see app/src/main/java/in/techwindow/academy/update/).
#
# Usage: run from android-native/ after bumping versionCode/versionName in
# app/build.gradle.kts and building:
#   gradle :app:assembleRelease
#   ./release.sh <versionCode> <versionName> "<notes>" [force]
#
# Example: ./release.sh 10 "10.0" "Added Google sign-in" force
set -euo pipefail

VERSION_CODE="$1"; VERSION_NAME="$2"; NOTES="${3:-}"; FORCE="${4:-}"
APK="app/build/outputs/apk/release/app-release.apk"
SUPABASE_URL="https://nynjkqkxvoqieobmndyi.supabase.co"
ANON_KEY="sb_publishable_1XtdYsv37aJz18WaGLq0fg_RMr4Z-M9"
FN_URL="$SUPABASE_URL/functions/v1/app-release"
# Shared secret for the "app-release" edge function (supabase/functions/app-release/index.ts).
# Kept here, not as a dashboard secret, because the deploy tooling used to build this
# project cannot type a value into the Supabase dashboard on its own.
SECRET="82913982d77eeee43bfa5a8820ba0ab82a260bb3d0f71c4f"
APK_PATH="app-release-v${VERSION_CODE}.apk"
FORCE_JSON="false"; [ "$FORCE" = "force" ] && FORCE_JSON="true"

[ -f "$APK" ] || { echo "Build it first: gradle :app:assembleRelease" >&2; exit 1; }

echo "Requesting signed upload URL for $APK_PATH ..."
SIGN_RES=$(curl -sS -X POST "$FN_URL" -H "Content-Type: application/json" \
  -d "{\"secret\":\"$SECRET\",\"action\":\"sign-upload\",\"path\":\"$APK_PATH\"}")
SIGNED_URL=$(echo "$SIGN_RES" | python3 -c "import json,sys;print(json.load(sys.stdin)['signedUrl'])")

echo "Uploading $(du -h "$APK" | cut -f1) ..."
curl -sS -X PUT "$SIGNED_URL" -H "apikey: $ANON_KEY" \
  -H "Content-Type: application/vnd.android.package-archive" -H "x-upsert: true" \
  --data-binary @"$APK"
echo

echo "Publishing version.json ..."
curl -sS -X POST "$FN_URL" -H "Content-Type: application/json" \
  -d "{\"secret\":\"$SECRET\",\"action\":\"publish\",\"versionCode\":$VERSION_CODE,\"versionName\":\"$VERSION_NAME\",\"apkPath\":\"$APK_PATH\",\"forceUpdate\":$FORCE_JSON,\"notes\":$(python3 -c "import json,sys;print(json.dumps(sys.argv[1]))" "$NOTES")}"
echo
echo "Done. Phones with an older versionCode will see an update prompt on next launch."
