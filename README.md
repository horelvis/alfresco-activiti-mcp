# APS MCP Extension

An MCP (Model Context Protocol) server that runs **inside** Alfresco Process
Services (APS) 25.2.3 as an extension JAR. It lets an MCP client (e.g. Claude
Code) create and evolve BPMN process models, forms, and app definitions, and
publish apps — each tool running with the permissions of the authenticated APS
user.

## How it works

- The extension ships as a JAR dropped into `activiti-app/WEB-INF/lib`.
- It mounts a Streamable HTTP MCP endpoint at
  **`/activiti-app/api/enterprise/mcp`**, behind the APS `/api` security
  filter — every MCP request is already authenticated as an APS user before any
  tool runs.
- Authentication uses a dedicated Keycloak client (`aps-mcp`); there is no
  backdoor and no Basic Auth. Each tool executes in the caller's APS security
  context.

## Tools

| Tool | Purpose |
|------|---------|
| `list_models` | List process / form / app models (optional type + name filter) |
| `get_model` | Return a model's definition (BPMN, form JSON, app JSON, editor JSON) |
| `create_process_model` / `update_process_model` | Create/version a BPMN process; missing diagram layout is generated automatically |
| `create_form_model` / `update_form_model` | Create/version a form from form-definition JSON (field types validated) |
| `create_app_definition` / `update_app_definition` / `publish_app_definition` | Bundle processes into an app and publish/deploy it to the caller |

An MCP **resource** `aps://reference/form-and-task` documents the supported form
field types and how a user task references a form.

## Build

Requires Java 17 and Maven. The build depends on proprietary APS jars that are
**not** committed; extract them from the APS image first:

```bash
bash scripts/extract-aps-libs.sh          # populates aps-mcp-extension/aps-libs/
export JAVA_HOME=$(/usr/libexec/java_home -v 17)
cd aps-mcp-extension && mvn test           # unit tests
```

Integration tests need a running stack and are gated behind `APS_IT=1`:

```bash
cd aps-mcp-extension && APS_IT=1 mvn -Dtest='*IT' test
```

## Image + deploy

The extension is layered onto the official APS image and run via a compose
override in **this** repo (the stack's own compose is never edited):

```bash
cd aps-mcp-extension && mvn -DskipTests package
docker build -t aps-mcp:dev -f docker/Dockerfile .
docker compose \
  -f /path/to/alfresco-stack/compose.yaml \
  -f docker/compose.override.yaml \
  up -d process-services
```

## Keycloak client + smoke test

```bash
# Create/update the dedicated aps-mcp Keycloak client (idempotent)
bash scripts/keycloak-setup-client.sh

# Fetch/cache a token and print the Authorization header
bash scripts/mcp-auth-headers.sh

# Verify the live endpoint: 200 with a valid bearer, 401 with a bogus one
bash scripts/mcp-smoke.sh
```

## Client setup

See [docs/client-setup.md](docs/client-setup.md) for the `.mcp.json` block and
environment variables.
