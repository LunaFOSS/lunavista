#!/usr/bin/env bash
set -euo pipefail
trap 'echo "CI script test failed at line $LINENO" >&2' ERR
scripts=$(realpath "$(dirname "$0")")
exec bash "$scripts/test-ci-downloads.sh"
