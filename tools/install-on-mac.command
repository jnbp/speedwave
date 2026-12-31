#!/bin/bash
# Double-click: builds phone and watch with Android Studio's own tools and installs each app on
# the matching device that is connected (cable or wireless debugging).
cd "$(dirname "$0")/.." || exit 1
LOG="$PWD/install.log"
exec > >(tee "$LOG") 2>&1

for studio in "/Applications/Android Studio.app" "$HOME/Applications/Android Studio.app"; do
  [ -d "$studio/Contents/jbr/Contents/Home" ] && export JAVA_HOME="$studio/Contents/jbr/Contents/Home"
done
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
if [ -z "$JAVA_HOME" ] || [ ! -d "$ANDROID_HOME" ]; then
  echo "Android Studio or its SDK was not found. Open Android Studio once and try again."
  exit 1
fi

echo "Building phone and watch. The first time takes a few minutes."
if ! sh ./gradlew :core:test :app:assembleStaging :wear:assembleStaging; then
  echo; echo "The build failed. The reason is in install.log."
  exit 1
fi

ADB="$ANDROID_HOME/platform-tools/adb"
FOUND=0
for device in $("$ADB" devices | awk 'NR>1 && $2=="device" {print $1}'); do
  FOUND=1
  if "$ADB" -s "$device" shell getprop ro.build.characteristics | grep -q watch; then module=wear; else module=app; fi
  echo; echo "Installing $module on $("$ADB" -s "$device" shell getprop ro.product.model | tr -d '\r')"
  result="$("$ADB" -s "$device" install -r "$module/build/outputs/apk/staging/$module-staging.apk" < /dev/null 2>&1)"
  echo "$result"
  if echo "$result" | grep -q "UPDATE_INCOMPATIBLE\|signatures do not match"; then
    echo "Speedwave from Google Play is installed there and has another signature. Uninstall it on that device, then double-click again."
  fi
done
[ "$FOUND" = 0 ] && echo && echo "Built. No phone or watch is connected: connect one and double-click again."
echo; echo "Done."
