#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

command -v node >/dev/null || { echo "Install Node.js 20 or newer." >&2; exit 1; }
command -v java >/dev/null || { echo "Install JDK 25 or newer." >&2; exit 1; }
node_major=$(node -p "Number(process.versions.node.split('.')[0])")
java_version=$(java -version 2>&1 | sed -nE '1s/.*version "([0-9]+).*/\1/p; 1s/.*openjdk ([0-9]+).*/\1/p')
if ((node_major < 20)); then
  echo "Node.js 20 or newer is required (found $node_major)." >&2
  exit 1
fi
if [[ -z "$java_version" ]] || ((java_version < 25)); then
  echo "JDK 25 or newer is required to run the Gradle Wrapper." >&2
  exit 1
fi
if [[ ! -x game-mod/gradlew ]]; then
  echo "Gradle Wrapper is missing or not executable: game-mod/gradlew" >&2
  exit 1
fi

echo "[1/4] Running launcher tests..."
npm test
echo "[2/4] Building the 1.21.x PvP variants..."
node scripts/build-fabric-variants.js
echo "[3/4] Installing launcher dependencies..."
npm install
echo "[4/4] Packaging the Linux AppImage..."
npm run dist:linux
