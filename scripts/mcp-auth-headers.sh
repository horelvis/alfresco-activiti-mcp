#!/usr/bin/env bash
# Claude Code `headersHelper`: print a JSON object of HTTP headers to stdout.
# Fetches/caches a Keycloak access token for the `aps-mcp` client and refreshes
# it before expiry, so a session survives the short token lifespan. Only the
# JSON object goes to stdout; everything else goes to stderr.
set -euo pipefail

KC_BASE="${KC_BASE:-http://localhost:8080/auth}"
REALM="${APS_MCP_REALM:-alfresco}"
CLIENT_ID="${APS_MCP_CLIENT:-aps-mcp}"
APS_MCP_USER="${APS_MCP_USER:-admin}"
APS_MCP_PASS="${APS_MCP_PASS:-admin}"
TOKEN_URL="${KC_BASE}/realms/${REALM}/protocol/openid-connect/token"
CACHE="${APS_MCP_TOKEN_CACHE:-${TMPDIR:-/tmp}/aps-mcp-token-$(id -u).json}"

emit() { # read access_token from the cache file and print the header JSON
  python3 - "$CACHE" <<'PY'
import json,sys
with open(sys.argv[1]) as f: d=json.load(f)
print(json.dumps({"Authorization": "Bearer %s" % d["access_token"]}))
PY
}

save() { # $1 = file with token response json; add absolute expiry; write mode 600
  python3 - "$1" "$CACHE" <<'PY'
import json,sys,time,os
d=json.load(open(sys.argv[1]))
if "access_token" not in d:
    sys.stderr.write("token response missing access_token: %s\n" % d); sys.exit(1)
d["_expiry"]=time.time()+int(d.get("expires_in",300))
fd=os.open(sys.argv[2], os.O_WRONLY|os.O_CREAT|os.O_TRUNC, 0o600)
with os.fdopen(fd,"w") as f: json.dump(d,f)
PY
}

fresh() { # 0 if cached token is valid >30s from now
  [ -f "$CACHE" ] || return 1
  python3 - "$CACHE" <<'PY' 2>/dev/null
import json,sys,time
try:
    d=json.load(open(sys.argv[1]))
    sys.exit(0 if d.get("_expiry",0)-time.time()>30 else 1)
except Exception:
    sys.exit(1)
PY
}

password_grant() {
  curl -fsS --data-urlencode "grant_type=password" \
    --data-urlencode "client_id=${CLIENT_ID}" \
    --data-urlencode "username=${APS_MCP_USER}" \
    --data-urlencode "password=${APS_MCP_PASS}" "$TOKEN_URL"
}

refresh_grant() {
  local rt; rt="$(python3 -c 'import json,sys;print(json.load(open(sys.argv[1])).get("refresh_token",""))' "$CACHE" 2>/dev/null || true)"
  [ -n "$rt" ] || return 1
  curl -fsS --data-urlencode "grant_type=refresh_token" \
    --data-urlencode "client_id=${CLIENT_ID}" \
    --data-urlencode "refresh_token=${rt}" "$TOKEN_URL"
}

if fresh; then
  emit; exit 0
fi

RAW="$(mktemp)"; trap 'rm -f "$RAW"' EXIT

if refresh_grant >"$RAW" 2>/dev/null && save "$RAW" 2>/dev/null; then
  emit; exit 0
fi

password_grant >"$RAW"
save "$RAW"
emit
