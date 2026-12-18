#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.."
if [[ $# != 1 || ! $1 =~ ^[a-z][a-z0-9_]{0,63}$ || ! -f src/testMod/resources/captures/$1.json ]]; then
    echo "Usage: scripts/verify-capture.sh SCENARIO (a scenario name from src/testMod/resources/captures/)" >&2
    exit 2
fi
exec ./gradlew verifyCaptures "-PcaptureOnly=$1" --max-workers=1 --console=plain
