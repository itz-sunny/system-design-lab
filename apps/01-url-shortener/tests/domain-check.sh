#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
if command -v javac >/dev/null 2>&1; then
  compiler=(javac)
else
  compiler=(java -m jdk.compiler/com.sun.tools.javac.Main)
fi
"${compiler[@]}" -d "$out" backend/src/main/java/dev/systemdesignlab/shortener/{Base62,LinkRules}.java tests/DomainCheck.java
java -cp "$out" dev.systemdesignlab.shortener.DomainCheck
