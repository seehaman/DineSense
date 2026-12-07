#!/bin/sh
# Compile and start the DineSense table screen. Run from anywhere. Extra arguments (e.g. --sim) go to the app.
cd "$(dirname "$0")" || exit 1
rm -rf out
javac --release 11 -encoding UTF-8 -cp "lib/*" -d out src/dinesense/*.java || exit 1
# FlatLaf loads a small native macOS helper; Java 17+ asks for this flag, Java 11 does not know it.
NATIVE=""
java --enable-native-access=ALL-UNNAMED -version >/dev/null 2>&1 && NATIVE="--enable-native-access=ALL-UNNAMED"
exec java $NATIVE -cp "lib/*:out" dinesense.Main .. "$@"
