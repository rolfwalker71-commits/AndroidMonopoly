#!/bin/sh
# Baut die signierte Release-APK und veröffentlicht sie als GitHub-Release
# (APK + icon.png als Assets). Aufruf: sh scripts/release.sh [Version] ["Notizen"]
# Das App-Update liest den versionCode aus dem Dateinamen Eidgenoss-<Version>-<versionCode>.apk.
# Version (z. B. 1.0.1) wird in app/build.gradle.kts als versionName gesetzt,
# versionCode im Format yyyymmddNN (NN = Zähler des Tages).
set -e
cd "$(dirname "$0")/.."
GRADLE=app/build.gradle.kts

if [ -n "$1" ] && [ "$1" != "$(sed -n 's/.*versionName = "\(.*\)".*/\1/p' "$GRADLE")" ]; then
  sed -i '' "s/versionName = \".*\"/versionName = \"$1\"/" "$GRADLE"
  TODAY=$(date +%Y%m%d)
  CUR=$(sed -n 's/.*versionCode = \([0-9]*\).*/\1/p' "$GRADLE")
  case "$CUR" in
    ${TODAY}*) NEXT=$((CUR + 1)) ;;
    *) NEXT=${TODAY}01 ;;
  esac
  sed -i '' "s/versionCode = [0-9]*/versionCode = $NEXT/" "$GRADLE"
fi
VERSION=$(sed -n 's/.*versionName = "\(.*\)".*/\1/p' "$GRADLE")
CODE=$(sed -n 's/.*versionCode = \([0-9]*\).*/\1/p' "$GRADLE")
NOTES=${2:-"Eidgenoss $VERSION für Android. Installation: APK laden und öffnen. Bestehende Installationen aktualisieren sich über Einstellungen → App-Update."}
[ -f keystore.properties ] || { echo "keystore.properties fehlt (Signierschlüssel)"; exit 1; }

./gradlew --no-daemon -q :app:testDebugUnitTest :app:assembleRelease
mkdir -p release
APK=release/Eidgenoss-$VERSION-$CODE.apk
cp app/build/outputs/apk/release/app-release.apk "$APK"
cp app/src/main/ic_launcher-playstore.png release/icon.png
"$ANDROID_HOME/build-tools/36.1.0/apksigner" verify "$APK" 2>/dev/null || ~/Library/Android/sdk/build-tools/36.1.0/apksigner verify "$APK"

git add -A
# COMMIT_TRAILER: optionaler letzter Absatz der Commit-Nachricht
git diff --cached --quiet || git commit -q -m "Version $VERSION ($CODE)" ${COMMIT_TRAILER:+-m "$COMMIT_TRAILER"}
git push
gh release create "v$VERSION" "$APK" release/icon.png \
  --title "Eidgenoss $VERSION" \
  --notes "$NOTES"
echo "Veröffentlicht: v$VERSION"
