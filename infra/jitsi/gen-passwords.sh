#!/usr/bin/env bash
#
# Fills the empty credentials of infra/jitsi/.env with fresh random values.
# Mirrors the intent of docker-jitsi-meet's own gen-passwords.sh: no value is
# ever written into a tracked file, and an existing value is never replaced.
#
# Usage:  ./gen-passwords.sh            # from infra/jitsi
#         ./gen-passwords.sh --rotate   # generate new values even if present
#
set -euo pipefail

cd "$(dirname "$0")"

ENV_FILE=".env"
ROTATE=0
[ "${1:-}" = "--rotate" ] && ROTATE=1

if [ ! -f "$ENV_FILE" ]; then
    if [ ! -f .env.example ]; then
        echo "error: neither .env nor .env.example exists in $(pwd)" >&2
        exit 1
    fi
    cp .env.example "$ENV_FILE"
    echo "created $ENV_FILE from .env.example"
fi

# set_secret KEY BYTES
#   BYTES=16 -> 32 hex characters (XMPP passwords)
#   BYTES=32 -> 64 hex characters (JWT HMAC secret, 256 bits)
set_secret() {
    local key="$1" bytes="$2" current value

    current="$(sed -n "s/^${key}=//p" "$ENV_FILE" | head -n1)"

    if [ -n "$current" ] && [ "$ROTATE" -ne 1 ]; then
        echo "keep  ${key} (already set)"
        return 0
    fi

    value="$(openssl rand -hex "$bytes")"
    if grep -qE "^${key}=" "$ENV_FILE"; then
        # Hex and base64-free, so the value is safe as a sed replacement.
        sed -i "s|^${key}=.*|${key}=${value}|" "$ENV_FILE"
    else
        printf '%s=%s\n' "$key" "$value" >> "$ENV_FILE"
    fi
    echo "set   ${key}"
}

command -v openssl >/dev/null 2>&1 || {
    echo "error: openssl is required" >&2
    exit 1
}

set_secret JICOFO_AUTH_PASSWORD       16
set_secret JVB_AUTH_PASSWORD          16
set_secret JICOFO_COMPONENT_SECRET    16
set_secret JWT_APP_SECRET             32

echo
echo "Credentials written to $(pwd)/${ENV_FILE} (git-ignored)."
echo "Copy JWT_APP_SECRET and JWT_APP_ID into the Hamyar backend environment:"
echo "  HAMYAR_JITSI_APP_SECRET=<the same value>"
echo "  HAMYAR_JITSI_APP_ID=<JWT_APP_ID>"
