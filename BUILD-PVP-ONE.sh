#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

if (($# == 0)); then
  echo "Usage: ./BUILD-PVP-ONE.sh 1.21.11" >&2
  exit 2
fi

exec node scripts/build-fabric-variants.js --only "$@"
