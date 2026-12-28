#!/bin/bash
# Builds DeskClock.apk. Needs Ubuntu packages: aapt apksigner zipalign dalvik-exchange
# libandroid-23-java android-framework-res default-jdk-headless, and Kotlin 2.0.21 (set KOTLIN_HOME).
set -euo pipefail
cd "$(dirname "$0")"
K=${KOTLIN_HOME:-/opt/k/kotlinc}
JAR=/usr/lib/android-sdk/platforms/android-23/android.jar
RES=/usr/share/android-framework-res/framework-res.apk
rm -rf build; mkdir -p build/classes build/stdlib
"$K/bin/kotlinc" src/*.kt -classpath "$JAR" -no-jdk -jvm-target 1.8 -Xlambdas=class -Xsam-conversions=class -Xstring-concat=inline -d build/classes
(cd build/stdlib && unzip -qo "$K/lib/kotlin-stdlib.jar" 'kotlin/*.class' -x 'kotlin/js/*')
dalvik-exchange --dex --min-sdk-version=26 --output=build/classes.dex build/classes build/stdlib
aapt package -f -M AndroidManifest.xml -S res -A assets -I "$RES" -0 arsc -F build/raw.apk
(cd build && aapt add raw.apk classes.dex >/dev/null)
zipalign -p -f 4 build/raw.apk build/aligned.apk
[ -f desk-clock.keystore ] || keytool -genkeypair -keystore desk-clock.keystore -storepass deskclock -keypass deskclock -alias clock -keyalg RSA -keysize 2048 -validity 20000 -dname "CN=Desk Clock" 2>/dev/null
apksigner sign --ks desk-clock.keystore --ks-pass pass:deskclock --out DeskClock.apk build/aligned.apk
apksigner verify --verbose DeskClock.apk 2>/dev/null | grep -E '^Verif'
