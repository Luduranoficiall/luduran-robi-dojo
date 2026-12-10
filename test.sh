#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
./build.sh
if [ -n "${JAVA_HOME:-}" ]; then JAVA="$JAVA_HOME/bin/java"; else JAVA="$(command -v java)"; fi
"$JAVA" -Dstdout.encoding=UTF-8 -Dfile.encoding=UTF-8 -cp out com.luduran.robidojo.TestMain
