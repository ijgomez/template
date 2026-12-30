#!/bin/sh
# Lee redis_password de credentials.env y arranca Redis como caché (sin persistencia).
set -eu
CREDENTIALS_FILE="${CREDENTIALS_FILE:-/run/secrets/credentials}"
if [ ! -r "$CREDENTIALS_FILE" ]; then
  echo "Required credentials file is not readable: $CREDENTIALS_FILE" >&2
  exit 1
fi
REDIS_PASSWORD="$(sed -n 's/^redis_password=//p' "$CREDENTIALS_FILE" | tr -d '\r')"
if [ -z "$REDIS_PASSWORD" ]; then
  echo "redis_password missing from credentials file" >&2
  exit 1
fi
# Caché desechable: sin RDB/AOF, memoria acotada y expulsión LRU de cualquier clave.
exec redis-server \
  --requirepass "$REDIS_PASSWORD" \
  --save "" \
  --appendonly no \
  --maxmemory "${REDIS_MAXMEMORY:-256mb}" \
  --maxmemory-policy allkeys-lru
