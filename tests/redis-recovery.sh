#!/usr/bin/env bash
# Only run against a disposable Compose stack. Stops and recreates Redis.
set -euo pipefail
redis() { docker compose exec -T redis redis-cli --raw "$@"; }
docker compose up --wait -d redis
key="seatline:recovery-test:$$"
trap 'redis DEL "$key" >/dev/null || true' EXIT
[[ $(redis CONFIG GET appendonly | tail -1) == yes ]]
[[ $(redis CONFIG GET appendfsync | tail -1) == everysec ]]
[[ $(redis CONFIG GET save | tail -1) == "900 1 300 10 60 10000" ]]
[[ $(redis SET "$key" snapshot EX 600) == OK ]]
[[ $(redis SAVE) == OK ]]

# Boot a second Redis from the snapshot alone, using an isolated directory and Unix socket.
docker compose exec -T redis sh -eu -s -- "$key" <<'RESTORE'
key=$1
dir=$(mktemp -d)
sock="$dir/redis.sock"
unset REDISCLI_AUTH
cleanup() {
    if [ -S "$sock" ]; then redis-cli -s "$sock" shutdown nosave >/dev/null || true; fi
    rm -rf "$dir"
}
trap cleanup EXIT
cp /data/dump.rdb "$dir/dump.rdb"
redis-server --port 0 --unixsocket "$sock" --dir "$dir" --appendonly no --save "" \
    --daemonize yes --pidfile "$dir/redis.pid" --logfile "$dir/redis.log"
i=0
until [ "$(redis-cli -s "$sock" --raw ping 2>/dev/null)" = PONG ]; do
    i=$((i+1)); [ "$i" -lt 50 ] || exit 1
    sleep 0.1
done
[ "$(redis-cli -s "$sock" --raw GET "$key")" = snapshot ]
[ "$(redis-cli -s "$sock" --raw TTL "$key")" -gt 0 ]
RESTORE

# SET and WAITAOF use the same connection. Confirm local fsync before killing the process.
ack=$(printf 'SET %s journal EX 600\nWAITAOF 1 0 10000\n' "$key" | redis)
[[ "$ack" == $'OK\n1\n0' ]]
docker compose kill -s SIGKILL redis
docker compose up --wait -d --no-deps --force-recreate redis
[[ $(redis GET "$key") == journal ]]
(( $(redis TTL "$key") > 0 ))
echo "Passed snapshot-only restore and acknowledged AOF crash recovery."
