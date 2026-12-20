#!/usr/bin/env bash
set +x
set -euo pipefail

usage() {
    cat <<'EOF'
Usage: ./build-release.sh [keystore [alias]]

Build a release APK with an existing signing key.
Missing values are prompted for; passwords are hidden.
LUNA_KEYSTORE_FILE, LUNA_KEY_ALIAS, LUNA_KEYSTORE_PASSWORD and
LUNA_KEY_PASSWORD can also be supplied through the environment.
Relative keystore paths are resolved from the current directory.
EOF
}

fail() {
    printf '%s\n' "$1" >&2
    exit 1
}

prompt() {
    local variable=$1 label=$2 secret=${3:-false}
    [[ -t 0 ]] || fail "Missing $variable; set it or run in a terminal."
    if [[ $secret == true ]]; then
        if ! IFS= read -r -s -p "$label" "$variable"; then
            printf '\n' >&2
            fail "Input cancelled."
        fi
        printf '\n' >&2
    else
        IFS= read -r -p "$label" "$variable" || fail "Input cancelled."
    fi
}

if [[ ${1-} == --help || ${1-} == -h ]]; then
    usage
    exit 0
fi
if (( $# > 2 )); then
    usage >&2
    exit 1
fi

LUNA_KEYSTORE_FILE=${1-${LUNA_KEYSTORE_FILE-}}
LUNA_KEY_ALIAS=${2-${LUNA_KEY_ALIAS-}}

if [[ -z $LUNA_KEYSTORE_FILE ]]; then
    prompt LUNA_KEYSTORE_FILE 'Keystore path: '
fi
[[ -n $LUNA_KEYSTORE_FILE ]] || fail 'Keystore path is required.'
[[ -f $LUNA_KEYSTORE_FILE && -r $LUNA_KEYSTORE_FILE ]] || fail "Keystore is not a readable file: $LUNA_KEYSTORE_FILE"
if [[ $LUNA_KEYSTORE_FILE != /* ]]; then
    LUNA_KEYSTORE_FILE="$PWD/$LUNA_KEYSTORE_FILE"
fi

if [[ -z $LUNA_KEY_ALIAS ]]; then
    prompt LUNA_KEY_ALIAS 'Key alias: '
fi
[[ -n $LUNA_KEY_ALIAS ]] || fail 'Key alias is required.'

if [[ -z ${LUNA_KEYSTORE_PASSWORD-} ]]; then
    prompt LUNA_KEYSTORE_PASSWORD 'Keystore password: ' true
fi
[[ -n $LUNA_KEYSTORE_PASSWORD ]] || fail 'Keystore password is required.'

if [[ -z ${LUNA_KEY_PASSWORD-} ]]; then
    prompt LUNA_KEY_PASSWORD 'Key password (Enter to use keystore password): ' true
    LUNA_KEY_PASSWORD=${LUNA_KEY_PASSWORD:-$LUNA_KEYSTORE_PASSWORD}
fi

export LUNA_KEYSTORE_FILE LUNA_KEY_ALIAS LUNA_KEYSTORE_PASSWORD LUNA_KEY_PASSWORD
release_project_dir=$(CDPATH= cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
cd -- "$release_project_dir"
./gradlew :app:assembleRelease -PsignReleaseWithDebugKey=false
printf '\nSigned APK: %s/app/build/outputs/apk/release/app-release.apk\n' "$release_project_dir"
