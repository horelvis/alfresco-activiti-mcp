# APS MCP Extension

**Repository:** <https://github.com/horelvis/alfresco-activiti-mcp>

[![CI](https://github.com/horelvis/alfresco-activiti-mcp/actions/workflows/ci.yml/badge.svg)](https://github.com/horelvis/alfresco-activiti-mcp/actions/workflows/ci.yml)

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

## For AI agents

An agent driving this server (via an MCP client) should follow this workflow to
build a working app:

1. **Form first.** Call `create_form_model` with a `{ "fields": [...] }` JSON;
   keep the returned **model id**. Use only the supported field `type` values
   (see the `aps://reference/form-and-task` MCP resource) — unknown types are
   rejected, and every field needs non-empty `id`, `name`, `type`.
2. **Process.** Author BPMN with a unique `process id`/`key`. Link each user
   task to its form via the editor-JSON property `formreference`
   (`{ "id": <formModelId>, "name": "..." }`), and give the task an assignee
   (`activiti:assignee="$INITIATOR"` for the starter). Omit `<bpmndi>` layout —
   the server generates it. Call `create_process_model`; keep the id.
3. **App.** `create_app_definition` with `processModelIds: [<processId>]`; keep
   the id.
4. **Publish.** `publish_app_definition` and confirm `deployed=true`.

Read a definition back with `get_model` (`format`: `bpmn`, `form_json`,
`app_json`, `editor_json`); discover existing models with `list_models`. On a
validation error, fix the input and retry — never invent field types or ids.

Claude Code users: the repo ships a **`activiti-bpm-forms`** skill
(`.claude/skills/activiti-bpm-forms/`) that encodes this workflow.

## Build

Requires Java 17 and Maven. The build depends on proprietary APS jars that are
**not** committed; extract them from the APS image first:

```bash
git clone https://github.com/horelvis/alfresco-activiti-mcp.git
cd alfresco-activiti-mcp
bash scripts/extract-aps-libs.sh          # populates aps-mcp-extension/aps-libs/
export JAVA_HOME=$(/usr/libexec/java_home -v 17)
cd aps-mcp-extension && mvn test           # unit tests
```

Integration tests need a running stack and are gated behind `APS_IT=1`:

```bash
cd aps-mcp-extension && APS_IT=1 mvn -Dtest='*IT' test
```

## Continuous integration

GitHub Actions ([`.github/workflows/ci.yml`](.github/workflows/ci.yml)) runs the
unit tests on every push and pull request to `main` (JDK 17). The build needs
the proprietary APS jars, which the workflow extracts from the
`alfresco/process-services:25.2.3` image at run time.

That image pulls anonymously, so the workflow is green without extra setup. Two
optional repository secrets switch the pull to an **authenticated** one (higher
Docker Hub rate limits):

| Secret | Purpose |
|--------|---------|
| `DOCKERHUB_USER` | Docker Hub username |
| `DOCKERHUB_TOKEN` | Docker Hub access token (read-only is enough) |

The Docker-login step is skipped when `DOCKERHUB_USER` is unset. Override the
image with the `APS_IMAGE` repository variable if you mirror it elsewhere.
Integration tests (`*IT`) need a running APS stack and stay gated behind
`APS_IT`; CI does not run them.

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
