#!/usr/bin/env bash
# Build the signed release APK of ScanDeck and (optionally) install it.
#
#   scripts/build-apk.sh            build it and copy it to releases/android/
#   scripts/build-apk.sh --install  …and install with `adb install -r --user current`
#
# Signing uses the Toolify keystore, exactly like DroidDeck: put these in the git-ignored
# android/local.properties (or the environment):
#   TOOLIFY_ANDROID_KEYSTORE_FILE=/Users/<you>/Documents/AndroidKeys/toolify-release.jks
#   TOOLIFY_ANDROID_KEYSTORE_PASSWORD=…
#   TOOLIFY_ANDROID_KEY_ALIAS=…
#   TOOLIFY_ANDROID_KEY_PASSWORD=…
# The keystore never goes in this repo. With more than one device attached, set ANDROID_SERIAL.
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT/android"
SDK="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
[[ -d "$SDK" ]] || SDK="$HOME/Android/Sdk"

# Gradle needs a full JDK 17–21 (with jlink).
if [[ -z "${JAVA_HOME:-}" || ! -x "${JAVA_HOME}/bin/jlink" ]]; then
  for c in /opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home /Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home /usr/lib/jvm/java-21-openjdk; do
    if [[ -x "$c/bin/jlink" ]]; then export JAVA_HOME="$c"; break; fi
  done
fi
[[ -x "${JAVA_HOME:-/nonexistent}/bin/jlink" ]] || { echo "Need a JDK 17/21 with jlink (brew install openjdk@21)" >&2; exit 1; }

if [[ ! -f local.properties ]] || ! grep -q '^sdk.dir=' local.properties; then
  echo "sdk.dir=$SDK" >> local.properties
fi
if ! grep -q '^TOOLIFY_ANDROID_KEYSTORE_FILE=' local.properties && [[ -z "${TOOLIFY_ANDROID_KEYSTORE_FILE:-}" ]]; then
  echo "Signing not configured: add TOOLIFY_ANDROID_KEYSTORE_FILE/PASSWORD/KEY_ALIAS/KEY_PASSWORD to android/local.properties" >&2
  exit 1
fi

# Version code = commit count (override with SCANDECK_VERSION_CODE).
if git -C "$ROOT" rev-parse >/dev/null 2>&1; then
  export SCANDECK_VERSION_CODE="${SCANDECK_VERSION_CODE:-$(git -C "$ROOT" rev-list --count HEAD)}"
fi

./gradlew --no-daemon assembleRelease
APK="$ROOT/android/app/build/outputs/apk/release/app-release.apk"
APKSIGNER="$SDK/build-tools/$(ls "$SDK/build-tools" | sort -V | tail -1)/apksigner"
"$APKSIGNER" verify --print-certs "$APK" | head -3 || true

VERSION="$(sed -n 's/^ *versionName = "\(.*\)"/\1/p' app/build.gradle.kts | head -1)"
OUT="$ROOT/releases/android/ScanDeck $VERSION.apk"
mkdir -p "$ROOT/releases/android"
cp "$APK" "$OUT"
echo "Built $OUT (version code ${SCANDECK_VERSION_CODE:-?})"

if [[ "${1:-}" == "--install" ]]; then
  ADB=("$SDK/platform-tools/adb")
  # DroidDeck runs its own adb server (port 5038) and holds the USB interface while open.
  DROIDDECK_ADB="$ROOT/../DroidDeck/vendor/platform-tools/adb"
  if ! "${ADB[@]}" devices | sed 1d | grep -qw device && [[ -x "$DROIDDECK_ADB" ]] && pgrep -if droiddeck >/dev/null; then
    ADB=("$DROIDDECK_ADB" -P 5038)
  fi
  # `--user current` keeps Samsung's Dual Messenger profile from getting a second copy.
  "${ADB[@]}" install -r --user current "$OUT"
fi
