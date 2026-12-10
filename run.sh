#!/usr/bin/env bash
# Sobe a demonstração local. Sem variáveis da Meta, nenhum WhatsApp de produção é tocado.
set -euo pipefail
cd "$(dirname "$0")"
./build.sh
if [ -n "${JAVA_HOME:-}" ]; then JAVA="$JAVA_HOME/bin/java"; else JAVA="$(command -v java)"; fi
PORT="${PORT:-8080}" "$JAVA" -Dstdout.encoding=UTF-8 -Dfile.encoding=UTF-8 -cp out com.luduran.robidojo.Main
