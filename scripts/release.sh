#!/bin/sh
# Baut die signierte Release-APK und veröffentlicht sie als GitHub-Release
# (APK + icon.png als Assets). Aufruf: sh scripts/release.sh [Version]
# Version (z. B. 1.0.1) wird in app/build.gradle.kts als versionName gesetzt,
# versionCode im Format yyyymmddNN (NN = Zähler des Tages).
set -e
cd "$(dirname "$0")/.."
GRADLE=app/build.gradle.kts

if [ -n "$1" ]; then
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
[ -f keystore.properties ] || { echo "keystore.properties fehlt (Signierschlüssel)"; exit 1; }

./gradlew --no-daemon -q :app:testDebugUnitTest :app:assembleRelease
mkdir -p release
APK=release/Eidgenoss-$VERSION.apk
cp app/build/outputs/apk/release/app-release.apk "$APK"
cp app/src/main/ic_launcher-playstore.png release/icon.png
"$ANDROID_HOME/build-tools/36.1.0/apksigner" verify "$APK" 2>/dev/null || ~/Library/Android/sdk/build-tools/36.1.0/apksigner verify "$APK"

git add -A
git commit -m "Version $VERSION" >/dev/null 2>&1 || true
git push
gh release create "v$VERSION" "$APK" release/icon.png \
  --title "Eidgenoss $VERSION" \
  --notes "Android-APK von Eidgenoss $VERSION. Installation: APK auf das Gerät laden und öffnen (Installation aus unbekannten Quellen erlauben)."
echo "Veröffentlicht: v$VERSION"
