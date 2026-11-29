#!/usr/bin/env bash
# The math unit tests (app/src/test/java/dev/inknotes/math) on the JVM, without Gradle or the
# Android SDK: kotlinc + a small stand-in for JUnit (junit/Shim.kt). Seconds, not minutes.
#   tools/jvm/test.sh                 all test classes of the math package
#   tools/jvm/test.sh MathPageTest    some of them
# With build/crohme present (tools/formula-bench.sh --fetch) the CROHME bench runs too.
set -euo pipefail
cd "$(dirname "$0")/../.."
KOTLINC=$(realpath -m "${KOTLINC:-build/kotlinc}")
OUT=$(realpath -m "${OUT:-build/jvm-test}")
M=app/src/main/java/dev/inknotes
T=app/src/test/java/dev/inknotes/math
[ -x "$KOTLINC/bin/kotlinc" ] || tools/jvm/setup.sh
if [ -d build/crohme/CROHME_full_v2 ]; then export CROHME_DIR="$PWD/build/crohme/CROHME_full_v2"; fi
export FORMULA_EXPORT=${FORMULA_EXPORT:-/tmp/formulas.tsv}
# A clean output: after a failed compile no old classes are left to run unnoticed.
rm -rf "$OUT"
mkdir -p "$OUT"
# MathNotes needs ML Kit (Android): left out; LayoutTuner is a tool, not a test.
"$KOTLINC/bin/kotlinc" $(ls $M/math/*.kt | grep -v MathNotes) $M/data/Lang.kt $M/data/Cards.kt $M/data/WebDav.kt $M/data/SyncPlan.kt $M/data/BasePalette.kt $M/editor/Tidy.kt $M/editor/Trim.kt $M/editor/ShapeRecognizer.kt $M/search/Spelling.kt $M/speech/Transcripts.kt \
  $(ls $T/*.kt | grep -v LayoutTuner) app/src/test/java/dev/inknotes/data/CardsTest.kt app/src/test/java/dev/inknotes/data/WebDavTest.kt app/src/test/java/dev/inknotes/data/SyncPlanTest.kt app/src/test/java/dev/inknotes/editor/TrimTest.kt app/src/test/java/dev/inknotes/editor/ShapeRecognizerTest.kt app/src/test/java/dev/inknotes/speech/TranscriptsTest.kt app/src/test/java/dev/inknotes/data/SafetyRulesTest.kt app/src/test/java/dev/inknotes/data/BasePaletteTest.kt app/src/sharedTest/java/dev/inknotes/math/*.kt \
  tools/jvm/junit/Shim.kt tools/jvm/junit/Toggle.kt -d "$OUT" > "$OUT.log" 2>&1 || true
if grep -q "error:" "$OUT.log"; then grep -E "error" "$OUT.log" | head -20; echo "compile failed: nothing run"; exit 1; fi
if [ $# -gt 0 ]; then CLASSES="$*"; else CLASSES="$(grep -ho "^class [A-Za-z0-9]*Test\b" $T/*.kt | awk '{print $2}' | sort -u) data.CardsTest data.WebDavTest data.SyncPlanTest editor.TrimTest editor.ShapeRecognizerTest speech.TranscriptsTest data.SafetyRulesTest data.BasePaletteTest"; fi
cd app
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp "$OUT:$KOTLINC/lib/kotlin-stdlib.jar:src/test/resources" org.junit.Runner \
  $(for t in $CLASSES; do case $t in *.*) echo dev.inknotes.$t ;; *) echo dev.inknotes.math.$t ;; esac; done) 2>&1 | grep -v JAVA_TOOL
