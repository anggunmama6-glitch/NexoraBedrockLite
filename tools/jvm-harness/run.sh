#!/bin/bash
# Harness JVM murni: mengompilasi subset kode TANPA android/androidx + seluruh tes, lalu menjalankannya dengan runner tiruan JUnit4.
# BUKAN Gradle dan BUKAN JUnit/org.json asli (lihat README.md di folder ini). Pemakaian: ./run.sh [filter-kelas]
# Butuh: JDK 17+, kotlinc 2.x (env KOTLINC_HOME = folder berisi bin/kotlinc dan lib/kotlin-stdlib.jar).
set -e
H=$(cd "$(dirname "$0")" && pwd); P=$(cd "$H/../.." && pwd)
: "${KOTLINC_HOME:?set KOTLINC_HOME ke folder kompiler Kotlin}"
OUT=$(mktemp -d); SH=$OUT/shim; mkdir -p $SH $OUT/main $OUT/test
javac -d $SH $(find $H/shim -name '*.java')
STD=$KOTLINC_HOME/lib/kotlin-stdlib.jar
MAIN=$(grep -L -E '^import (android|androidx)\.' $(find $P/app/src/main -name '*.kt') | grep -v '/ui/')
TEST=$(find $P/app/src/test -name '*.kt')
$KOTLINC_HOME/bin/kotlinc -no-stdlib -cp $STD:$SH -jvm-target 17 -nowarn $MAIN -d $OUT/main
$KOTLINC_HOME/bin/kotlinc -no-stdlib -cp $STD:$SH:$OUT/main -jvm-target 17 -Xfriend-paths=$OUT/main -nowarn $TEST -d $OUT/test
cp -r $OUT/main/* $OUT/test/
java -Dnexora.projectDir=$P -cp $STD:$SH:$OUT/test org.junit.runner.NexoraRunner $OUT/test "${1:-}"
