#!/bin/sh
# Compile the table and run the Java tests. Run from anywhere.
cd "$(dirname "$0")/.." || exit 1
rm -rf table/out tests/java/out
javac --release 11 -encoding UTF-8 -cp "table/lib/*" -d table/out table/src/dinesense/*.java || exit 1
javac --release 11 -encoding UTF-8 -cp "table/lib/*:table/out" -d tests/java/out tests/java/*.java || exit 1
status=0
for test in tests/java/*Test.java; do
	name=$(basename "$test" .java)
	echo "== $name"
	java -Djava.awt.headless=true -cp "table/lib/*:table/out:tests/java/out" "$name" || status=1
done
exit $status
