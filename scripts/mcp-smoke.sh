#!/usr/bin/env bash
# Smoke test: MCP `initialize` against the live APS endpoint must succeed with a
# Keycloak bearer (200 + JSON-RPC result) and be rejected (401) without one.
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
ENDPOINT="${APS_MCP_ENDPOINT:-http://localhost:8080/activiti-app/api/enterprise/mcp}"
ACCEPT='application/json, text/event-stream'
INIT='{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-06-18","capabilities":{},"clientInfo":{"name":"smoke","version":"0"}}}'

note() { echo "[smoke] $*" >&2; }

# Authorized call
AUTH_HEADER="$(bash "${HERE}/mcp-auth-headers.sh" | python3 -c 'import json,sys;print(json.load(sys.stdin)["Authorization"])')"
body="$(mktemp)"; trap 'rm -f "$body"' EXIT
code="$(curl -s -o "$body" -w '%{http_code}' -X POST "$ENDPOINT" \
  -H "Authorization: ${AUTH_HEADER}" -H "Accept: ${ACCEPT}" \
  -H 'Content-Type: application/json' --data "$INIT")"
note "authorized initialize -> HTTP ${code}"
if [ "$code" != "200" ]; then note "FAIL: expected 200"; cat "$body" >&2; exit 1; fi
if ! grep -qE '"result"|serverInfo|aps-mcp' "$body"; then
  note "FAIL: no MCP result in body"; cat "$body" >&2; exit 1
fi
note "PASS: got MCP initialize result"

# Unauthorized call (bogus token)
code="$(curl -s -o /dev/null -w '%{http_code}' -X POST "$ENDPOINT" \
  -H 'Authorization: Bearer bogus.token.value' -H "Accept: ${ACCEPT}" \
  -H 'Content-Type: application/json' --data "$INIT")"
note "bogus-token initialize -> HTTP ${code}"
if [ "$code" != "401" ]; then note "FAIL: expected 401"; exit 1; fi
note "PASS: unauthorized rejected with 401"
note "smoke OK"
