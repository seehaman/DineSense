#!/bin/sh
# Compile and start the DineSense table screen. Run from anywhere.
cd "$(dirname "$0")" || exit 1
rm -rf out
javac --release 11 -encoding UTF-8 -cp "lib/*" -d out src/dinesense/*.java || exit 1
exec java -cp "lib/*:out" dinesense.Main ..
