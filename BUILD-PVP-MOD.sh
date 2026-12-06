#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/game-mod"
exec ./gradlew build
