#!/bin/bash
# 命令行构建（不依赖 Gradle / Android Studio）
# 需要：JDK 17+、Android SDK（platform android-30 的 android.jar、build-tools 的 aapt/d8.jar/apksigner.jar）
set -e
cd "$(dirname "$0")"

ANDROID_SDK_ROOT="${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}"
ANDROID_JAR="${ANDROID_JAR:-$ANDROID_SDK_ROOT/platforms/android-30/android.jar}"
if [ -z "$BUILD_TOOLS" ]; then
  BUILD_TOOLS=$(ls -d "$ANDROID_SDK_ROOT"/build-tools/* 2>/dev/null | sort -V | tail -1)
fi
D8_JAR="${D8_JAR:-$BUILD_TOOLS/lib/d8.jar}"
APKSIGNER_JAR="${APKSIGNER_JAR:-$BUILD_TOOLS/lib/apksigner.jar}"
AAPT="${AAPT:-aapt}"
KEYSTORE="${KEYSTORE:-debug.keystore}"

for f in "$ANDROID_JAR" "$D8_JAR" "$APKSIGNER_JAR"; do
  [ -f "$f" ] || { echo "缺少文件: $f"; exit 1; }
done

if [ ! -f "$KEYSTORE" ]; then
  echo "生成签名密钥 $KEYSTORE ..."
  keytool -genkeypair -keystore "$KEYSTORE" -alias k -keyalg RSA -keysize 2048 \
    -validity 10000 -storepass android -keypass android \
    -dname "CN=vivo-earbud-popup" >/dev/null 2>&1
fi

rm -rf obj dexout gen; mkdir -p obj dexout gen
"$AAPT" package -f -m -J gen -M AndroidManifest.xml -S res -I "$ANDROID_JAR" 2>/dev/null || true
javac -source 1.8 -target 1.8 -bootclasspath "$ANDROID_JAR" -d obj $(find src -name "*.java") 2>&1 | grep -v "^Note:" || true
java -cp "$D8_JAR" com.android.tools.r8.D8 --min-api 26 --lib "$ANDROID_JAR" --output dexout $(find obj -name "*.class") 2>&1 | head -5
"$AAPT" package -f -M AndroidManifest.xml -S res -I "$ANDROID_JAR" -F unsigned.apk 2>/dev/null
python3 pack.py
java -jar "$APKSIGNER_JAR" sign --ks "$KEYSTORE" --ks-pass pass:android \
     --key-pass pass:android --min-sdk-version 26 --out final.apk aligned.apk
echo "BUILD OK: $(ls -la final.apk | awk '{print $5}') bytes"
