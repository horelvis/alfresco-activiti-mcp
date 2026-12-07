#!/usr/bin/env bash
# Create/ensure the dedicated Keycloak client `aps-mcp` in realm `alfresco`,
# public + direct access grants, with a longer access-token lifespan for dev.
# Idempotent. No secrets are stored; admin creds come from env.
set -euo pipefail

KC_BASE="${KC_BASE:-http://localhost:8080/auth}"
REALM="${APS_MCP_REALM:-alfresco}"
CLIENT_ID="${APS_MCP_CLIENT:-aps-mcp}"
LIFESPAN="${APS_MCP_TOKEN_LIFESPAN:-3600}"
KC_ADMIN_USER="${KC_ADMIN_USER:-admin}"
KC_ADMIN_PASS="${KC_ADMIN_PASS:-admin}"

note() { echo "[keycloak-setup] $*" >&2; }

admin_token() {
  curl -fsS --data-urlencode "grant_type=password" \
    --data-urlencode "client_id=admin-cli" \
    --data-urlencode "username=${KC_ADMIN_USER}" \
    --data-urlencode "password=${KC_ADMIN_PASS}" \
    "${KC_BASE}/realms/master/protocol/openid-connect/token" \
    | python3 -c 'import sys,json;print(json.load(sys.stdin)["access_token"])'
}

AT="$(admin_token)"
AUTH=(-H "Authorization: Bearer ${AT}")

# Existing client?
CID="$(curl -fsS "${AUTH[@]}" "${KC_BASE}/admin/realms/${REALM}/clients?clientId=${CLIENT_ID}" \
  | python3 -c 'import sys,json;d=json.load(sys.stdin);print(d[0]["id"] if d else "")')"

PAYLOAD="$(python3 -c "import json,os;print(json.dumps({
  'clientId': '${CLIENT_ID}',
  'enabled': True,
  'publicClient': True,
  'directAccessGrantsEnabled': True,
  'standardFlowEnabled': False,
  'serviceAccountsEnabled': False,
  'attributes': {'access.token.lifespan': '${LIFESPAN}'}
}))")"

if [ -z "${CID}" ]; then
  note "creating client ${CLIENT_ID} in realm ${REALM} (token lifespan ${LIFESPAN}s)"
  curl -fsS -X POST "${AUTH[@]}" -H 'Content-Type: application/json' \
    -d "${PAYLOAD}" "${KC_BASE}/admin/realms/${REALM}/clients" >/dev/null
else
  note "updating client ${CLIENT_ID} (${CID}) token lifespan to ${LIFESPAN}s"
  curl -fsS -X PUT "${AUTH[@]}" -H 'Content-Type: application/json' \
    -d "${PAYLOAD}" "${KC_BASE}/admin/realms/${REALM}/clients/${CID}" >/dev/null
fi
note "done"
