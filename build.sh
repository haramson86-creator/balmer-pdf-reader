#!/bin/sh
# Compila el APK sin Gradle, solo con el SDK de Android y el JDK.
set -e
cd "$(dirname "$0")"
SDK="${ANDROID_HOME:-$LOCALAPPDATA/Android/Sdk}"
SDK="$(cygpath -m "$SDK")"
JAVA_HOME="${JAVA_HOME:-C:/Program Files/Android/Android Studio/jbr}"
export JAVA_HOME
BT="$SDK/build-tools/36.0.0"
JAR="$SDK/platforms/android-36/android.jar"
OUT=out
. ./version.properties
rm -rf $OUT && mkdir -p $OUT/classes $OUT/dex
sed 's/<manifest /<manifest package="com.lectorpdf.app" android:versionCode="'"$versionCode"'" android:versionName="'"$versionName"'" /' app/src/main/AndroidManifest.xml > $OUT/AndroidManifest.xml
"$BT/aapt2" compile --dir app/src/main/res -o $OUT/res.zip
"$BT/aapt2" link -o $OUT/base.apk -I "$JAR" --manifest $OUT/AndroidManifest.xml --min-sdk-version 24 --target-sdk-version 36 $OUT/res.zip
"$JAVA_HOME/bin/javac" -encoding UTF-8 --release 17 -classpath "$JAR" -d $OUT/classes app/src/main/java/com/lectorpdf/app/*.java
"$JAVA_HOME/bin/jar" cf $OUT/classes.jar -C $OUT/classes .
"$JAVA_HOME/bin/java" -cp "$BT/lib/d8.jar" com.android.tools.r8.D8 --min-api 24 --lib "$JAR" --output $OUT/dex $OUT/classes.jar
(cd $OUT/dex && "$JAVA_HOME/bin/jar" uf ../base.apk classes.dex)
"$BT/zipalign" -f 4 $OUT/base.apk $OUT/aligned.apk
# Clave de producción, fuera del repositorio.
KEYS="$(cygpath -m "$USERPROFILE")/.balmer-keys"
[ -f "$KEYS/balmer.jks" ] || { echo "Falta la clave de firma en $KEYS"; exit 1; }
"$JAVA_HOME/bin/java" -jar "$BT/lib/apksigner.jar" sign --ks "$KEYS/balmer.jks" --ks-key-alias balmer --ks-pass "file:$KEYS/password.txt" --out BalmerPDFReader.apk $OUT/aligned.apk
"$JAVA_HOME/bin/java" -jar "$BT/lib/apksigner.jar" verify BalmerPDFReader.apk
