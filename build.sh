#!/usr/bin/env bash
# Build sem Maven e sem dependência externa. Só precisa de JDK 21.
set -euo pipefail
cd "$(dirname "$0")"
if [ -n "${JAVA_HOME:-}" ]; then JAVAC="$JAVA_HOME/bin/javac"; else JAVAC="$(command -v javac)"; fi
rm -rf out
mkdir -p out
find src/main/java src/test/java -name '*.java' > out/fontes.txt
"$JAVAC" -encoding UTF-8 -d out @out/fontes.txt
echo "Compilado em out/ com $("$JAVAC" -version 2>&1)"
