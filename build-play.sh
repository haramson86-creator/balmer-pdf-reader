#!/bin/sh
# Genera el AAB para Google Play (sin actualizador propio: Play lo prohíbe y actualiza solo).
# Uso: sh build-play.sh [versionCode] [versionName]
set -e
cd "$(dirname "$0")"
. ./version.properties
CODE="${1:-$versionCode}"; NAME="${2:-$versionName}"
ID=com.balmer.pdfreader
SDK="$(cygpath -m "${ANDROID_HOME:-$LOCALAPPDATA/Android/Sdk}")"
JAVA_HOME="${JAVA_HOME:-C:/Program Files/Android/Android Studio/jbr}"
BT="$SDK/build-tools/36.0.0"; JAR="$SDK/platforms/android-36/android.jar"
KEYS="$(cygpath -m "$USERPROFILE")/.balmer-keys"
CACHE="$(cygpath -m "$USERPROFILE")/.gradle/caches/modules-2/files-2.1"
OUT=out/play
rm -rf $OUT && mkdir -p $OUT/src $OUT/classes $OUT/dex $OUT/module/manifest $OUT/module/dex

# Copia del código sin las partes de GitHub.
cp app/src/main/java/com/lectorpdf/app/*.java $OUT/src/
rm $OUT/src/Updater.java $OUT/src/UpdateJob.java $OUT/src/InstallReceiver.java
sed -i '/Updater\.check/d' $OUT/src/LibraryActivity.java
sed -i 's#https://github.com/haramson86-creator/balmer-pdf-reader/releases/latest#https://play.google.com/store/apps/details?id='$ID'#; s/Descarga el APK aquí/Descárgala aquí/' $OUT/src/LibraryActivity.java
# Las clases conservan su paquete; solo cambia el identificador de la app en Play.
sed '/<!-- github/,/<!-- \/github -->/d' app/src/main/AndroidManifest.xml \
  | sed 's/android:name="\./android:name="com.lectorpdf.app./; s/<manifest /<manifest package="'$ID'" android:versionCode="'$CODE'" android:versionName="'$NAME'" /' > $OUT/AndroidManifest.xml

"$BT/aapt2" compile --dir app/src/main/res -o $OUT/res.zip
"$BT/aapt2" link --proto-format -o $OUT/base.apk -I "$JAR" --manifest $OUT/AndroidManifest.xml --min-sdk-version 24 --target-sdk-version 36 $OUT/res.zip
"$JAVA_HOME/bin/javac" -encoding UTF-8 --release 17 -classpath "$JAR" -d $OUT/classes $OUT/src/*.java
"$JAVA_HOME/bin/jar" cf $OUT/classes.jar -C $OUT/classes .
"$JAVA_HOME/bin/java" -cp "$BT/lib/d8.jar" com.android.tools.r8.D8 --release --min-api 24 --lib "$JAR" --output $OUT/dex $OUT/classes.jar

(cd $OUT/module && "$JAVA_HOME/bin/jar" xf ../base.apk && mv AndroidManifest.xml manifest/)
cp $OUT/dex/classes.dex $OUT/module/dex/
(cd $OUT/module && "$JAVA_HOME/bin/jar" cfM ../base.zip .)

# bundletool y sus dependencias salen de la caché de Gradle.
python play/classpath.py "$CACHE" $OUT/cp.args
rm -f BalmerPDFReader.aab
"$JAVA_HOME/bin/java" @$OUT/cp.args com.android.tools.build.bundletool.BundleToolMain build-bundle --modules=$OUT/base.zip --output=BalmerPDFReader.aab
"$JAVA_HOME/bin/jarsigner" -keystore "$KEYS/balmer.jks" -storepass:file "$KEYS/password.txt" -sigalg SHA256withRSA -digestalg SHA-256 BalmerPDFReader.aab balmer
"$JAVA_HOME/bin/java" @$OUT/cp.args com.android.tools.build.bundletool.BundleToolMain validate --bundle=BalmerPDFReader.aab >/dev/null
echo "Listo: BalmerPDFReader.aab ($ID $NAME, código $CODE)"
