#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")"
export PATH="$ANDROID_HOME/build-tools/34.0.0:$PATH"
jarfile="$ANDROID_HOME/platforms/android-34/android.jar"
s=../signing
rm -rf out
mkdir -p out/{classes,gen,dex}
aapt2 compile --dir src/main/res -o out/res.zip
sed 's/<manifest /<manifest package="app.steklo.batteryhub" /' src/main/AndroidManifest.xml > out/AndroidManifest.xml
aapt2 link -I "$jarfile" --manifest out/AndroidManifest.xml --java out/gen -o out/base.apk out/res.zip
javac --release 17 -encoding UTF-8 -cp "$jarfile" -d out/classes $(find src/main/java out/gen -name '*.java')
jar cf out/code.jar -C out/classes .
d8 --min-api 34 --lib "$jarfile" --output out/dex out/code.jar
(cd out/dex && zip -q ../base.apk classes.dex)
zipalign -f 4 out/base.apk out/aligned.apk
apksigner sign --ks "$s/BatteryHub.p12" --ks-pass file:"$s/password.txt" --ks-key-alias batteryhub --out out/BatteryHub.apk out/aligned.apk
apksigner verify --verbose --print-certs out/BatteryHub.apk
