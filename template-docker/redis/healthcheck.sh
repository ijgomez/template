#!/bin/sh
set -eu
CREDENTIALS_FILE="${CREDENTIALS_FILE:-/run/secrets/credentials}"
REDISCLI_AUTH="$(sed -n 's/^redis_password=//p' "$CREDENTIALS_FILE" | tr -d '\r')"
export REDISCLI_AUTH
[ "$(redis-cli ping)" = "PONG" ]
