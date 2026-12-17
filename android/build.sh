#!/bin/bash
# Bygger ../Maritim-Truck.apk med Android SDK. Øk VERSION ved hver ny utgave.
set -e; cd "$(dirname "$0")"; VERSION=${VERSION:-1}
S="$(cygpath -m "$ANDROID_HOME")"; B="$S/build-tools/36.0.0"; J="$S/platforms/android-36/android.jar"
rm -rf out; mkdir -p out/classes out/gen
rm -rf assets/flyfoto; rm -f assets/fly_*.webp; for f in ../flyfoto/*.webp; do [ -e "$f" ] && cp "$f" "assets/fly_$(basename "$f")"; done
python - <<'P'
s=open('../index.html',encoding='utf-8').read()
import re
s,n=re.subn(r'<link rel="stylesheet"[^>]*>\n','',s);assert n==1
# Eldre WebView uten light-dark(): bruk lys palett
fb=re.sub(r'light-dark\((#\w+),#\w+\)',r'\1',re.search(r':root\{color-scheme:light dark;.*?\}',s).group(0)).replace('light dark','light')
s=s.replace('</style>','@supports not (color:light-dark(#fff,#000)){'+fb+'}\n</style>',1)
open('assets/index.html','w',encoding='utf-8',newline='\n').write(s)
P
"$B/aapt2" compile --dir res -o out/res.zip
"$B/aapt2" link -o out/a.apk -I "$J" --manifest AndroidManifest.xml -A assets --java out/gen --min-sdk-version 26 --target-sdk-version 35 --version-code $VERSION --version-name 1.$VERSION out/res.zip
javac -encoding UTF-8 -source 11 -target 11 -Xlint:-options -cp "$J" -d out/classes $(find src out/gen -name '*.java')
java -cp "$B/lib/d8.jar" com.android.tools.r8.D8 --release --min-api 26 --lib "$J" --output out $(find out/classes -name '*.class')
(cd out && jar uf a.apk classes.dex)
"$B/zipalign" -f 4 out/a.apk out/b.apk
if [ ! -f signing.jks ]; then
  python -c "import secrets;open('signing.pass','w',newline='').write(secrets.token_hex(16))"
  keytool -genkeypair -keystore signing.jks -storepass:file signing.pass -alias app -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=Terminal opplaering"
fi
java -jar "$B/lib/apksigner.jar" sign --ks signing.jks --ks-pass file:signing.pass --out ../Maritim-Truck.apk out/b.apk
java -jar "$B/lib/apksigner.jar" verify --verbose ../Maritim-Truck.apk | head -5
"$B/aapt2" dump badging ../Maritim-Truck.apk | grep -E "^package|Sdk|permission|launchable"
