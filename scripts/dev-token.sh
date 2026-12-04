#!/usr/bin/env bash
# Prints an access token of a test user of the LOCAL Keycloak (realm nordal), obtained with the
# same flow as the browser: Authorization Code with PKCE (the client accepts no other flow).
# Usage: scripts/dev-token.sh [sophie|karim|julie|marc]     (default: sophie)
#   curl -H "Authorization: Bearer $(scripts/dev-token.sh karim)" http://localhost:8080/api/v1/me
# The password is read from deploy/compose/.env (ITSM_TEST_USER_PASSWORD); the token lasts 5 minutes.
set -euo pipefail

user="${1:-sophie}"
root="$(cd "$(dirname "$0")/.." && pwd)"
password="$(grep -E '^ITSM_TEST_USER_PASSWORD=' "$root/deploy/compose/.env" | cut -d= -f2-)"
[ -n "$password" ] || { echo "ITSM_TEST_USER_PASSWORD missing in deploy/compose/.env" >&2; exit 1; }

oidc="http://localhost:${KEYCLOAK_PORT:-8081}/realms/nordal/protocol/openid-connect"
redirect="http://localhost:4200/callback"
jar="$(mktemp)"
trap 'rm -f "$jar"' EXIT

base64url() { openssl base64 -A | tr '+/' '-_' | tr -d '='; }
verifier="$(openssl rand 48 | base64url)"
challenge="$(printf '%s' "$verifier" | openssl dgst -sha256 -binary | base64url)"

# 1. Login page (the session cookie goes to the jar), 2. form posted with the credentials.
page="$(curl -sf -c "$jar" -b "$jar" -G "$oidc/auth" \
  --data-urlencode client_id=itsm-frontend --data-urlencode response_type=code \
  --data-urlencode scope=openid --data-urlencode redirect_uri="$redirect" \
  --data-urlencode code_challenge="$challenge" --data-urlencode code_challenge_method=S256)"
action="$(printf '%s' "$page" | grep -oE 'action="[^"]+"' | head -1 | sed -e 's/^action="//' -e 's/"$//' -e 's/&amp;/\&/g')"
location="$(curl -s -o /dev/null -w '%{redirect_url}' -c "$jar" -b "$jar" "$action" \
  --data-urlencode username="$user" --data-urlencode password="$password")"
code="$(printf '%s' "$location" | grep -oE '[?&]code=[^&]+' | cut -d= -f2 || true)"
[ -n "$code" ] || { echo "Login refused for $user" >&2; exit 1; }

# 3. The code and the PKCE verifier are exchanged for the tokens.
curl -sf "$oidc/token" --data-urlencode grant_type=authorization_code \
  --data-urlencode client_id=itsm-frontend --data-urlencode code="$code" \
  --data-urlencode redirect_uri="$redirect" --data-urlencode code_verifier="$verifier" \
  | grep -oE '"access_token":"[^"]+"' | cut -d'"' -f4
