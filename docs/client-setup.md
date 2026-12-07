# MCP client setup

The APS MCP server speaks **Streamable HTTP** behind APS/Keycloak auth. An MCP
client connects over HTTP and attaches a bearer token via a headers helper
script, which fetches, caches, and refreshes the token automatically.

## `.mcp.json`

```json
{
  "mcpServers": {
    "aps": {
      "type": "http",
      "url": "http://localhost:8080/activiti-app/api/enterprise/mcp",
      "headersHelper": "scripts/mcp-auth-headers.sh"
    }
  }
}
```

> The endpoint lives under `/api/enterprise/**`, the path APS authorizes inside
> its `/api` dispatcher. A token valid on `/api/enterprise/profile` is valid
> here too.

## Environment variables

`scripts/mcp-auth-headers.sh` reads these (all have dev defaults):

| Variable | Default | Meaning |
|----------|---------|---------|
| `KC_BASE` | `http://localhost:8080/auth` | Keycloak base URL |
| `APS_MCP_REALM` | `alfresco` | Keycloak realm |
| `APS_MCP_CLIENT` | `aps-mcp` | dedicated public client id |
| `APS_MCP_USER` | `admin` | APS username |
| `APS_MCP_PASS` | `admin` | APS password |
| `APS_MCP_TOKEN_CACHE` | temp file | where the token/refresh token are cached |
| `APS_MCP_ENDPOINT` | `http://localhost:8080/activiti-app/api/enterprise/mcp` | used by the smoke test |

Credentials are only ever read by this local script from the environment; they
are never hardcoded in the extension.

## Token lifespan and auto-reconnect

Keycloak access tokens are short-lived (≈5 minutes by default). The headers
helper handles this transparently:

1. First call runs a password grant and caches the access + refresh tokens.
2. Later calls reuse the cached access token until it nears expiry.
3. When it has expired, the helper uses the **refresh token** to get a new
   access token without re-prompting for credentials.

So a long client session keeps working across token expiry — the client just
re-invokes the headers helper per request and always gets a fresh
`Authorization` header. The `aps-mcp` Keycloak client can be given a longer
token lifespan via `APS_MCP_TOKEN_LIFESPAN` when running
`scripts/keycloak-setup-client.sh`.
