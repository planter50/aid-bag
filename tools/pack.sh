#!/bin/bash
# Puts the Wikipedia file into the APK without compressing it, so the app can read it in place. Then aligns and signs the APK.
# usage: tools/pack.sh app-debug.apk wiki.zim out.apk
set -euo pipefail
BT=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1); W=$(mktemp -d -p .)
cp "$1" "$W/a.apk"; mkdir -p "$W/assets"; ln "$2" "$W/assets/wiki.zim" 2>/dev/null || cp "$2" "$W/assets/wiki.zim"
zip -q -d "$W/a.apk" 'META-INF/*.SF' 'META-INF/*.RSA' 'META-INF/MANIFEST.MF' || true
(cd "$W" && zip -q -0 a.apk assets/wiki.zim); rm -r "$W/assets"
"$BT/zipalign" -p 4 "$W/a.apk" "$3"; rm -r "$W"
"$BT/apksigner" -J-Xmx3g sign --ks app/test.keystore --ks-pass pass:android --key-pass pass:android --v1-signing-enabled false --v4-signing-enabled false "$3"
"$BT/apksigner" -J-Xmx3g verify "$3"; "$BT/zipalign" -c -p 4 "$3"; ls -l "$3"
[ "$(stat -c %s "$3")" -lt 2147483648 ] || { echo 'Too big for a GitHub release (2 GiB)'; exit 1; }
