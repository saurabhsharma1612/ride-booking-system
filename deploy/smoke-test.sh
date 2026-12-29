#!/usr/bin/env bash
# Checks a running server from the outside. It creates one rider account, so
# use it on a server that holds no real data.
# Usage: bash smoke-test.sh https://localhost [extra curl options, such as -k]
set -euo pipefail

server=$1
shift
curl_options=("$@")
body=$(mktemp)
trap 'rm -f "$body"' EXIT

fail() {
    echo "FAILED: $1" >&2
    cat "$body" >&2
    exit 1
}

# expect <status> <what is checked> <curl arguments>
expect() {
    local wanted=$1 what=$2 status
    shift 2
    status=$(curl -sS --max-time 20 "${curl_options[@]}" -o "$body" -w '%{http_code}' \
        -H 'Content-Type: application/json' "$@") || fail "$what"
    [ "$status" = "$wanted" ] || fail "$what: expected $wanted, got $status"
    echo "ok: $what"
}

for _ in $(seq 60); do
    curl -fsS "${curl_options[@]}" "$server/actuator/health" > "$body" 2>&1 && break
    sleep 2
done
expect 200 "the server is healthy" "$server/actuator/health"
! grep -q components "$body" || fail "health gives away more than the status"

plain=${server/https:/http:}
expect 308 "unencrypted requests are redirected" "$plain/actuator/health"

expect 403 "other management pages are closed" "$server/actuator/env"
expect 401 "the public test accounts don't exist" "$server/auth/login" \
    -d '{"email":"rider.test@example.com","password":"Rider@123"}'

email="smoke-$(date +%s)-$RANDOM@example.com"
login="\"email\":\"$email\",\"password\":\"Smoke-$RANDOM-$RANDOM\""
expect 201 "sign up" "$server/auth/signup" -d "{\"name\":\"Smoke test\",$login}"
expect 200 "log in" "$server/auth/login" -d "{$login}"
token=$(sed 's/.*"accessToken":"\([^"]*\)".*/\1/' "$body")
refresh_token=$(sed 's/.*"refreshToken":"\([^"]*\)".*/\1/' "$body")
auth="Authorization: Bearer $token"

expect 409 "free wallet credit is off" -H "$auth" "$server/wallet/top-up" -d '{"amount":100}'
expect 201 "request a ride (uses PostGIS)" -H "$auth" "$server/rider/ride/request" -d '{
    "pickupLocation":{"latitude":12.9716,"longitude":77.5946},
    "dropLocation":{"latitude":12.9352,"longitude":77.6245},
    "paymentMethod":"CASH"}'

# The connection stays open, so curl always stops at the time limit here. The
# server must have sent the first event, and a keep-alive 15 seconds later.
curl -sSN --max-time 20 "${curl_options[@]}" -H "$auth" "$server/rider/updates" > "$body" 2>/dev/null || true
grep -q '^event:current-state' "$body" || fail "live updates"
grep -q '^:' "$body" || fail "live updates stay open"
echo "ok: live updates arrive and stay open"

expect 403 "riders can't open the admin pages" -H "$auth" "$server/admin/users"
expect 200 "refresh the login" "$server/auth/refresh" -d "{\"refreshToken\":\"$refresh_token\"}"
expect 204 "log out" "$server/auth/logout" -d "{\"refreshToken\":\"$refresh_token\"}"
expect 403 "the login has ended" -H "$auth" "$server/rider/profile"
