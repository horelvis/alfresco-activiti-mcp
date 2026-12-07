# APS MCP Extension — Design

Date: 2026-12-07
Status: draft for approval

## Intent

Let an MCP client (Claude Code, Claude Desktop, any MCP-compatible agent) design
**process flows (BPMN) and forms** in Alfresco Process Services by natural
language, with the MCP server living **inside APS** as an extension rather than
as a separate service.

The user explicitly chose "inside APS". The value of that choice: the MCP
endpoint reuses APS authentication and permissions, and calls APS model
services directly, so there is no second service and no separate credential
store.

## Environment (verified 2026-12-07 from the image)

- Stack: docker compose project `alfresco-74-instance`, service `process-services`,
  image `alfresco/process-services:25.2.3`, Tomcat at `/usr/local/tomcat`,
  webapp `webapps/activiti-app`.
- Runtime: OpenJDK 17.0.17, Spring Boot 3.5.3, Spring 6.2.8,
  Spring Security 6.5.1, Jakarta Servlet 6.0, Jackson 2.19.1,
  activiti-engine 8.1.7, APS jars `activiti-app-{logic,rest,model,data}-25.2.3`.
- Extension hooks (from compiled config classes):
  - `ApiDispatcherServletConfiguration` scans `com.activiti.extension.api`
    → controllers there are served under `/activiti-app/api/**` and secured by
    APS API security (Basic Auth for local users).
  - `ActivitiEngineConfiguration` scans `com.activiti.extension.conf` and
    `com.activiti.extension.bean`.
- Relevant internal services: `com.activiti.service.api.ModelService`,
  `AppDefinitionService`, `editor.AppDefinitionPublishService`,
  `editor.AlfrescoFormService`; public REST equivalents in
  `com.activiti.api.ApiModelsResource`, `ApiAppDefinitionResource`.
- Auth (verified live 2026-12-07): APS runs with `IDENTITY_SERVICE_ENABLED=true`,
  so `/activiti-app/api/**` is protected by Keycloak bearer validation. Basic
  Auth `admin/admin` returns 401; a Keycloak bearer (realm `alfresco`, client
  `alfresco`, `admin/admin`) returns 200 but expires in 300s.
- Dev credentials: default install user `admin/admin`, used only to obtain a
  Keycloak token. Never hardcoded in the extension; the token is supplied by the
  MCP client as an `Authorization: Bearer` header and validated by APS.

## Goals

1. A JAR dropped into `activiti-app/WEB-INF/lib` that exposes one MCP endpoint
   (Streamable HTTP transport) at `/activiti-app/api/enterprise/mcp`.
2. Every MCP request is authenticated by APS and executes as the calling APS
   user; tools only do what that user could do in the APS modeler.
3. Tools to create and evolve, end to end:
   - process models (BPMN 2.0 XML),
   - form models (APS form definition JSON),
   - app definitions grouping processes,
   - publishing an app so its processes become deployable/startable.
4. Read tools so the agent can inspect what exists before changing it.
5. Reproducible build of a custom image (`FROM alfresco/process-services:25.2.3`
   + the JAR) wired into the existing compose file.

## Non-goals

- Running process instances, completing tasks, or any runtime operation.
- Deleting models or apps (agent mistakes must stay recoverable in the modeler).
- Supporting Activiti community / Activiti 7 or other APS versions.
- Identity Service / Keycloak OAuth for MCP clients (Basic Auth only in v1).
- A UI.

## Anti-goals (failure even if it "works")

- Bypassing APS permissions (e.g. running tools as a system user).
- Breaking APS startup or existing `/api` endpoints through dependency clashes.
- Credentials committed to the repo or baked into the image.
- Models created by the agent that do not open cleanly in the APS web modeler.

## Approaches considered

- **A. Extension inside APS (chosen by the user).** JAR in `WEB-INF/lib`,
  MCP endpoint served by APS's API dispatcher, tools call APS services.
  Trade-off: coupled to APS internals and its dependency set; every change
  means rebuild image + restart `process-services`.
- **B. Sidecar MCP server.** Separate compose service calling APS public REST.
  Faster iteration, zero risk to APS, but it is not an extension and needs its
  own credentials. Rejected by the user.

## Design

### Module layout (Maven, Java 17)

```
aps-mcp-extension/
  pom.xml                       # APS jars + Spring as provided scope
  src/main/java/com/activiti/extension/
    api/McpEndpointController   # @RestController, maps /mcp, delegates to transport
    conf/McpServerConfiguration # builds McpSyncServer + servlet transport, registers tools
    bean/mcp/tools/...          # one class per tool group: Processes, Forms, Apps
    bean/mcp/aps/ApsModelGateway# single adapter over APS services (ports & adapters)
  src/test/java/...             # unit tests per tool + gateway contract tests
docker/
  Dockerfile                    # FROM alfresco/process-services:25.2.3, COPY jar
  compose.override.yaml         # swaps process-services image for the custom one
```

Hexagonal split: tools (MCP-facing) depend only on the `ApsModelGateway` port;
the adapter is the only code touching `com.activiti.*` internals. That keeps the
APS coupling in one class and makes tools unit-testable with a fake gateway.

### MCP server

- Library: official MCP Java SDK (`io.modelcontextprotocol.sdk:mcp`) with
  its Jackson 2 JSON module, synchronous server, Streamable HTTP servlet
  transport. Dependencies already present in APS (Spring, Jackson, servlet API)
  are `provided`; anything the SDK brings that APS lacks is shaded/relocated
  inside the JAR to avoid clashes.
- Endpoint: `POST/GET /activiti-app/api/enterprise/mcp`, reached through APS's API
  dispatcher so APS security applies before any MCP code runs.
- The authenticated APS user (from the Spring Security context) is resolved
  per request and passed into each tool call.

### Tools (v1)

| Tool | Purpose |
|------|---------|
| `list_models` | List process / form / app models (filter by type, name). |
| `get_model` | Return a model's definition: BPMN XML, form JSON, or app JSON. |
| `create_process_model` | Create a process model from BPMN 2.0 XML (name, key, description). |
| `update_process_model` | Replace a process model's BPMN XML (new version). |
| `create_form_model` | Create a form from APS form-definition JSON. |
| `update_form_model` | Replace a form's definition (new version). |
| `create_app_definition` | Create an app grouping given process models (with icon/theme). |
| `update_app_definition` | Change an app's process list / metadata (avoids duplicate apps, since there is no delete). |
| `publish_app_definition` | Publish an app (engine deployment) and add it to the calling user's landing page so its processes are startable by that user. |

Linking a form to a user task uses the APS mechanism the modeler itself
writes: the user task's form reference pointing to the form model id (not a
plain `activiti:formKey` string). The builder confirms the exact attribute by
exporting a modeler-made process from 25.2.3. The tool descriptions and an MCP resource with a short
reference (supported form field types, how a user task references a form)
teach the agent the format.

BPMN diagram layout: the agent may omit BPMN DI. When DI is missing the
extension auto-generates it with `activiti-bpmn-layout` (already in APS
`WEB-INF/lib`, with jgraphx) before import, so models open cleanly in the
modeler.

Every write tool validates input before calling APS (BPMN parses; form JSON
matches the field schema) and returns APS errors verbatim as MCP tool errors.

### Build & run

- `mvn package` → `aps-mcp-extension-<ver>.jar`.
- `docker build` → `aps-mcp:<ver>` image.
- `docker/compose.override.yaml` lives in THIS repo (decided by the user
  2026-12-07); the stack's own `compose.yaml` in
  `/Users/horelvis/git/alfresco-74-instance` is never edited. The override only
  swaps the `process-services` image, so existing volumes, env and license
  mounts from the base compose still apply. Run with
  `docker compose -f <stack>/compose.yaml -f docker/compose.override.yaml up -d process-services`;
  reverting = dropping the second `-f`.
- Client config example (Claude Code): HTTP MCP server at
  `http://localhost:<port>/activiti-app/api/enterprise/mcp` with a Keycloak bearer token from
  an env var.

### Testing

- Unit: each tool against a fake `ApsModelGateway` (TDD).
- Integration: start the real stack, call the MCP endpoint over HTTP with
  `admin/admin` from env, create a process + form + app, publish it, and check
  it via APS public REST (`/api/enterprise/models`, app definitions).

## Calls made by the designer (correct any)

- v1 target client: Claude Code (HTTP MCP with a dynamic `Authorization: Bearer`
  header via `headersHelper`). Claude Desktop remote connectors need full OAuth
  discovery → out of v1.
- Auth model (decided 2026-12-07): keep the design principle — the MCP endpoint
  stays behind APS security, so every request carries a Keycloak bearer and each
  tool runs as that APS user. The extension does NOT do its own auth and is NOT
  exempted from the APS security filter.
- A dedicated Keycloak client (realm `alfresco`, e.g. `aps-mcp`) is created for
  dev with a longer access-token lifespan, so sessions don't break every 5
  minutes. Created via the Keycloak Admin REST API or admin console; recorded as
  a reproducible setup step, not committed secrets.
- Auto-reconnection is client-side (verified against Claude Code docs
  2026-12-07): `headersHelper` runs at connect and on reconnect (no caching);
  on a 401/403 Claude Code re-runs it, reconnects and retries once; a dropped
  session retries up to 5 times with backoff. The helper script caches the token
  and refreshes it (refresh_token, else re-fetch) before expiry. No server-side
  reconnection logic is needed. One open community report says helper headers
  sometimes don't reach HTTP requests → verified with a direct curl in Task 1.
- Scope: local dev, single APS container. Stateful in-memory MCP sessions are
  acceptable; no TLS, rate limiting or clustering work in v1.

- Basic Auth only in v1; OAuth via Identity Service later if needed.
- No delete tools, no runtime tools.
- BPMN XML as the process input format (agents write it well; it imports
  cleanly into the APS modeler) rather than APS's internal editor JSON.
- Endpoint path `/activiti-app/api/enterprise/mcp`.
- Maven, Java 17, MCP Java SDK.

## Left to the builder

- Exact APS service method signatures (adapter only) — verify against the
  25.2.3 jars; fall back to calling APS public REST in-process if internal
  services are unsuitable.
- Shading list after a dependency diff against `WEB-INF/lib`.
- Whether the API security filter chain needs an explicit matcher for `/mcp`
  (e.g. SSE/streaming responses, CSRF).
