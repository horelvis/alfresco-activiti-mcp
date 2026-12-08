# APS MCP Extension Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Ship a JAR that runs inside Alfresco Process Services 25.2.3 and exposes an MCP (Streamable HTTP) endpoint whose tools create and evolve BPMN process models, forms and apps as the calling APS user.

**Architecture:** A Spring `@Configuration` under `com.activiti.extension.conf` builds an MCP sync server on the MCP Java SDK servlet transport and mounts it at `/activiti-app/api/mcp`, behind APS's existing Keycloak-protected `/api` security filter. MCP tool handlers depend only on a single `ApsModelGateway` port; its one adapter is the only code touching `com.activiti.*` beans, which it autowires and calls in-process so every operation runs in the request's APS `SecurityContext`.

**Tech Stack:** Java 17, Maven, MCP Java SDK 2.2.0 (`mcp-core` + `mcp-json-jackson2`, shaded), APS 25.2.3 jars (`provided`), Docker, docker compose override, Keycloak (realm `alfresco`).

**Spec:** `docs/superpowers/specs/2026-12-07-aps-mcp-extension-design.md`

## Global Constraints

- Target image: `alfresco/process-services:25.2.3`; Java 17; Spring Boot 3.5.3 / Spring 6.2.8 / Jakarta Servlet 6.0 / Jackson 2.19.1 — all APS-provided deps are Maven scope `provided`.
- MCP SDK classes and any transitive dep not already in APS `WEB-INF/lib` (reactor-core, jspecify, networknt json-schema-validator) are shaded/relocated into the JAR; slf4j, jackson, servlet-api, spring are NOT shaded (provided by APS).
- Extension packages only: `@RestController`/servlet config under `com.activiti.extension.api`; Spring `@Configuration`/beans under `com.activiti.extension.conf` and `com.activiti.extension.bean`. APS scans only these.
- MCP endpoint path: `/activiti-app/api/mcp`. It stays behind the APS `/api` security filter; the extension never does its own auth and is never added to the filter's permit-all list.
- No tool deletes models or apps, and no tool runs or completes process instances.
- Credentials are never committed or baked into the image. `admin/admin` is used only by local setup/helper scripts to fetch a Keycloak token, read from env vars.
- Compose override and Dockerfile live in THIS repo under `docker/`; the stack repo `/Users/horelvis/git/alfresco-74-instance` is never edited.
- Artifact language English (code, identifiers, comments, tool descriptions, docs).

## Review Focus

- **Expired/invalid bearer token** → APS returns 401; the MCP tool call must surface a clear auth error, not a 500 or a hang (pinned in Task 2).
- **Malformed BPMN XML** passed to `create_process_model` → tool returns the APS/parse validation error as an MCP tool error, no partial model left behind (pinned in Task 4).
- **BPMN with no diagram (DI) info** → extension auto-generates layout so the model opens in the modeler; a process that still has no shapes is a failure (pinned in Task 4).
- **Form JSON missing required fields / unknown field type** → `create_form_model` returns a validation error, not a corrupt form (pinned in Task 5).
- **`publish_app_definition` on an app referencing an unsaved/unknown process id** → returns the APS error; no half-deployed app on the user's landing page (pinned in Task 6).

---

### Task 1: Maven module + MCP walking skeleton

First testable deliverable: the JAR builds and, in a unit test, the MCP sync server wires up with the transport provider and reports its server info and an empty tool list.

**Files:**
- Create: `aps-mcp-extension/pom.xml`
- Create: `aps-mcp-extension/src/main/java/com/activiti/extension/conf/McpServerConfiguration.java`
- Create: `aps-mcp-extension/src/main/java/com/activiti/extension/api/McpEndpointServletRegistration.java`
- Create: `aps-mcp-extension/src/main/java/com/activiti/extension/bean/mcp/ApsMcpServer.java`
- Test: `aps-mcp-extension/src/test/java/com/activiti/extension/bean/mcp/ApsMcpServerTest.java`

**Interfaces:**
- Consumes: nothing.
- Produces: `ApsMcpServer` — holds the built `McpSyncServer` and the `HttpServletStreamableServerTransportProvider` (endpoint `/mcp`), and exposes `McpSyncServer server()` and `jakarta.servlet.http.HttpServlet transportServlet()`. `McpServerConfiguration` is the `@Configuration` that builds `ApsMcpServer` as a bean. Tool specs are registered through `ApsMcpServer.addTool(SyncToolSpecification)` (later tasks call this).

- [ ] **Step 1: Write the failing test** — `ApsMcpServerTest`:
  - `builds_server_with_serverInfo_and_streamable_transport()`: construct `ApsMcpServer` with no tools; assert `server()` is non-null and `transportServlet()` is an `HttpServlet`.
  - `exposes_registered_tool()`: build with one stub `SyncToolSpecification` named `"ping"` via `addTool`; assert the server's listed tools contain `"ping"`.

- [ ] **Step 2: Run tests, verify they fail** — Run: `cd aps-mcp-extension && mvn -q test`. Expected: compile failure (classes absent).

- [ ] **Step 3: Write `pom.xml`** — packaging `jar`, Java 17; dependencies: APS jars (`activiti-app-logic`, `-rest`, `-model`, `-data`, `activiti-engine`, `activiti-bpmn-model`, `activiti-bpmn-layout`, spring, jackson, servlet-api) as `provided` resolved from a local `system`/`lib` path or an installed BOM; `io.modelcontextprotocol.sdk:mcp-core:2.2.0` and `:mcp-json-jackson2:2.2.0` as `compile`. Configure `maven-shade-plugin` to relocate `reactor`, `org.jspecify`, `com.networknt` under `com.activiti.extension.shaded.*` and to NOT include provided jars. One line, builder picks how APS jars are made available to Maven (install to local repo from the image vs. `system` scope).

- [ ] **Step 4: Implement the skeleton** — `ApsMcpServer` builds `McpJsonMapper` (jackson2), `HttpServletStreamableServerTransportProvider.builder().jsonMapper(...).mcpEndpoint("/mcp").build()`, and a `McpServer.sync(transport).serverInfo("aps-mcp", <ver>).build()`; `addTool` delegates to the SDK's runtime tool registration. `McpServerConfiguration` `@Bean` returns it. `McpEndpointServletRegistration` is a placeholder (filled in Task 2). SDK API ref: https://java.sdk.modelcontextprotocol.io/latest-snapshot/server/

- [ ] **Step 5: Run tests, verify pass** — Run: `cd aps-mcp-extension && mvn -q test`. Expected: PASS.

- [ ] **Step 6: Commit** — `git add aps-mcp-extension/pom.xml aps-mcp-extension/src && git commit -m "feat: MCP sync server skeleton for APS extension"`

---

### Task 2: Mount, deploy, and prove the authenticated endpoint end to end

Deliverable: from the host, an MCP `initialize` call to `http://localhost:8080/activiti-app/api/mcp` with a Keycloak bearer succeeds (HTTP 200 + MCP result), the same call with no/expired token gets 401, and the dedicated Keycloak client + headersHelper exist and work. This task resolves the one real mounting unknown (SDK transport is a raw `HttpServlet`, APS is a Spring WAR) and the "headers don't reach HTTP" community report.

**Files:**
- Modify: `aps-mcp-extension/src/main/java/com/activiti/extension/api/McpEndpointServletRegistration.java`
- Create: `docker/Dockerfile`
- Create: `docker/compose.override.yaml`
- Create: `scripts/keycloak-setup-client.sh`
- Create: `scripts/mcp-auth-headers.sh`
- Create: `scripts/mcp-smoke.sh`
- Test: `aps-mcp-extension/src/test/java/com/activiti/extension/api/McpEndpointServletRegistrationTest.java`

**Interfaces:**
- Consumes: `ApsMcpServer.transportServlet()` from Task 1.
- Produces: a mounted servlet at `/activiti-app/api/mcp`; `scripts/mcp-auth-headers.sh` prints `{"Authorization":"Bearer <token>"}` (the Claude Code `headersHelper` contract).

- [ ] **Step 1: Write the failing test** — `McpEndpointServletRegistrationTest.registers_transport_servlet_at_mcp_path()`: with a mock `ServletContext`, assert the registration calls `addServlet` mapped to `/mcp` (relative to the `/activiti-app/api` dispatcher) using the transport servlet. (Primary mounting approach: a `ServletContextInitializer`/`ServletContextAware` bean under `extension.conf`; fallback noted in Step 4.)

- [ ] **Step 2: Run test, verify it fails** — Run: `cd aps-mcp-extension && mvn -q -Dtest=McpEndpointServletRegistrationTest test`. Expected: FAIL (class incomplete).

- [ ] **Step 3: Implement mounting** — Register `ApsMcpServer.transportServlet()` programmatically on the APS `ServletContext` at the path that resolves to `/activiti-app/api/mcp`. Because the APS Keycloak filter matches `/api/*`, the mounted servlet inherits it — do NOT exempt it. If programmatic servlet registration is not honored in the APS WAR, fall back to a thin `@RestController` under `extension.api` mapped to `mcp/**` that bridges the request/response into the transport provider's handle method; keep whichever works and delete the other.

- [ ] **Step 4: Run test, verify pass** — Run: `cd aps-mcp-extension && mvn -q -Dtest=McpEndpointServletRegistrationTest test`. Expected: PASS.

- [ ] **Step 5: Keycloak dedicated client script** — `scripts/keycloak-setup-client.sh`: using an admin-cli token (master realm, `admin/admin` from env `KC_ADMIN_USER`/`KC_ADMIN_PASS`), create/ensure realm-`alfresco` client `aps-mcp` — public, `directAccessGrantsEnabled=true`, attribute `access.token.lifespan` = `${APS_MCP_TOKEN_LIFESPAN:-3600}`. Idempotent (skip if exists, else PUT attributes). Base URL `${KC_BASE:-http://localhost:8080/auth}`.

- [ ] **Step 6: headersHelper + smoke scripts** — `scripts/mcp-auth-headers.sh`: fetch/cache a token (client `aps-mcp`, grant `password`, `admin/admin` from env `APS_MCP_USER`/`APS_MCP_PASS`) in a mode-600 temp file, refresh via `refresh_token` (fall back to re-fetch) when within 30s of expiry, print `{"Authorization":"Bearer <token>"}`. `scripts/mcp-smoke.sh`: run the client script, POST an MCP `initialize` to the endpoint with that header, assert HTTP 200 and a JSON-RPC `result`; then POST with a bogus token and assert 401.

- [ ] **Step 7: Build image + override** — `docker/Dockerfile`: `FROM alfresco/process-services:25.2.3`, `COPY aps-mcp-extension-*.jar /usr/local/tomcat/webapps/activiti-app/WEB-INF/lib/`. `docker/compose.override.yaml`: service `process-services` with `image: aps-mcp:dev` (built from the Dockerfile) and nothing else, so base volumes/env/license still apply.

- [ ] **Step 8: Deploy and run the smoke test** — Run:
  ```bash
  cd aps-mcp-extension && mvn -q -DskipTests package
  docker build -t aps-mcp:dev -f ../docker/Dockerfile --build-arg JAR=$(ls target/aps-mcp-extension-*.jar) ..
  docker compose -f /Users/horelvis/git/alfresco-74-instance/compose.yaml -f ../docker/compose.override.yaml up -d process-services
  bash ../scripts/keycloak-setup-client.sh && bash ../scripts/mcp-smoke.sh
  ```
  Expected: APS healthy; smoke test prints 200 + MCP result, then 401 for the bogus token.

- [ ] **Step 9: Commit** — `git add aps-mcp-extension docker scripts && git commit -m "feat: mount MCP endpoint behind APS auth with Keycloak dev client"`

---

### Task 3: ApsModelGateway port + read tools

Deliverable: `list_models` and `get_model` work against live APS.

**Files:**
- Create: `aps-mcp-extension/src/main/java/com/activiti/extension/bean/mcp/aps/ApsModelGateway.java` (interface)
- Create: `aps-mcp-extension/src/main/java/com/activiti/extension/bean/mcp/aps/ApsModelGatewayImpl.java`
- Create: `aps-mcp-extension/src/main/java/com/activiti/extension/bean/mcp/tools/ReadTools.java`
- Test: `.../src/test/java/com/activiti/extension/bean/mcp/tools/ReadToolsTest.java`
- Test: `.../src/test/java/com/activiti/extension/bean/mcp/aps/ApsModelGatewayImplIT.java`

**Interfaces:**
- Consumes: `ApsMcpServer.addTool(...)` (Task 1).
- Produces: `ApsModelGateway` port with:
  - `List<ModelSummary> listModels(ModelKind kindOrNull, String nameFilterOrNull)`
  - `String getModelDefinition(long id, ModelFormat format)`
  where `ModelKind` is `PROCESS|FORM|APP`, `ModelFormat` is `BPMN|FORM_JSON|APP_JSON|EDITOR_JSON`, and `ModelSummary` is a record `(long id, String name, ModelKind kind, int version)`. `ReadTools.specifications(ApsModelGateway)` returns `List<SyncToolSpecification>`.

- [ ] **Step 1: Write failing unit tests** — `ReadToolsTest` with a fake `ApsModelGateway`:
  - `list_models_returns_summaries_as_text()`: fake returns two summaries; assert the `CallToolResult` text contains both names and ids.
  - `get_model_passes_format_through()`: call `get_model` with `{"id":5,"format":"bpmn"}`; assert gateway got `(5, BPMN)` and the result text equals the fake's returned XML.
  - `list_models_rejects_bad_kind()`: `{"type":"nope"}` → `isError` result naming valid kinds.

- [ ] **Step 2: Run, verify fail** — Run: `cd aps-mcp-extension && mvn -q -Dtest=ReadToolsTest test`. Expected: FAIL.

- [ ] **Step 3: Implement port + tools** — `ReadTools` builds the two `SyncToolSpecification`s (names `list_models`, `get_model`, input schemas per the Interfaces) delegating to the gateway; map unknown enum values to `CallToolResult.builder().isError(true)...`.

- [ ] **Step 4: Implement the adapter** — `ApsModelGatewayImpl` autowires APS beans `ModelService`, `ApiModelsResource`, `ApiModelResource`, `ApiModelBpmnResource`. `listModels` → `ApiModelsResource.getModels(...)`/`ModelService`, mapping APS model-type ints to `ModelKind`. `getModelDefinition`: `BPMN` → `ApiModelBpmnResource.getProcessModelBpmn20Xml`; `EDITOR_JSON`/`FORM_JSON`/`APP_JSON` → `ApiModelResource.getModelJSON`. Verify exact signatures against the 25.2.3 jars; this class is the only one importing `com.activiti.*`.

- [ ] **Step 5: Write integration test** — `ApsModelGatewayImplIT` (JUnit, enabled only when `APS_IT=1`): obtains a bearer via `scripts/mcp-auth-headers.sh`, drives the live endpoint, asserts `list_models` returns ≥0 rows without error and `get_model` on a seeded model returns non-empty content. Scratch state under `mktemp -d`.

- [ ] **Step 6: Run unit + IT** — Run: `cd aps-mcp-extension && mvn -q -Dtest=ReadToolsTest test` (PASS), then `APS_IT=1 mvn -q -Dtest=ApsModelGatewayImplIT test` against the running stack (PASS).

- [ ] **Step 7: Commit** — `git add aps-mcp-extension && git commit -m "feat: ApsModelGateway and read tools (list_models, get_model)"`

---

### Task 4: Process model tools

Deliverable: `create_process_model` and `update_process_model` create/version a process from BPMN XML, auto-generating diagram layout when absent, verified openable via `get_model` BPMN round-trip.

**Files:**
- Create: `.../bean/mcp/tools/ProcessTools.java`
- Create: `.../bean/mcp/aps/BpmnLayoutHelper.java`
- Modify: `ApsModelGateway.java`, `ApsModelGatewayImpl.java`
- Test: `.../tools/ProcessToolsTest.java`, `.../aps/BpmnLayoutHelperTest.java`, `.../aps/ProcessModelIT.java`

**Interfaces:**
- Consumes: `ApsModelGateway` (Task 3).
- Produces (added to the port): `ModelSummary createProcessModel(String name, String key, String descriptionOrNull, String bpmnXml)` and `ModelSummary updateProcessModel(long id, String bpmnXml, String commentOrNull)`. `BpmnLayoutHelper.ensureDiagramInterchange(String bpmnXml) -> String` (adds BPMN DI via `activiti-bpmn-layout` when none present, else returns input).

- [ ] **Step 1: Write failing tests** —
  - `BpmnLayoutHelperTest.adds_di_when_missing()`: input BPMN without `bpmndi:BPMNDiagram`; assert output contains `BPMNShape` for each flow node. `keeps_existing_di()`: input with DI unchanged.
  - `ProcessToolsTest` (fake gateway): `create_process_model_forwards_fields_and_layouts_xml()` — assert gateway received the name/key and a BPMN string containing DI; `create_rejects_malformed_bpmn()` — invalid XML → `isError` result with the parse message; `update_requires_id()`.

- [ ] **Step 2: Run, verify fail** — Run: `cd aps-mcp-extension && mvn -q -Dtest=ProcessToolsTest,BpmnLayoutHelperTest test`. Expected: FAIL.

- [ ] **Step 3: Implement layout helper** — parse with `BpmnXMLConverter`; if `BpmnModel` has no DI, run `activiti-bpmn-layout` (`BpmnAutoLayout`), re-serialize. Validate parse first; on parse error throw a typed `InvalidBpmnException` the tool maps to `isError`.

- [ ] **Step 4: Implement tools + adapter** — `ProcessTools` builds `create_process_model` (schema: `name`,`key`,`description?`,`bpmnXml`) and `update_process_model` (`id`,`bpmnXml`,`comment?`), calling `ensureDiagramInterchange` then the gateway. Adapter: `createProcessModel` builds a `ModelRepresentation` (type process) and imports the BPMN via the APS editor/convert path then `ApiModelsResource.createModel`/import; `updateProcessModel` via `ApiModelResource.importNewVersion`/`saveModel`. Verify signatures against jars.

- [ ] **Step 5: Run unit tests, verify pass** — Run: `cd aps-mcp-extension && mvn -q -Dtest=ProcessToolsTest,BpmnLayoutHelperTest test`. Expected: PASS.

- [ ] **Step 6: Integration round-trip** — `ProcessModelIT` (`APS_IT=1`): `create_process_model` with a minimal 1-user-task BPMN lacking DI; assert success, then `get_model` BPMN contains `BPMNShape`; `update_process_model` with a 2-task version; assert version incremented.

- [ ] **Step 7: Run IT** — Run: `APS_IT=1 mvn -q -Dtest=ProcessModelIT test`. Expected: PASS. Rebuild image + redeploy first (Task 2 Step 8 commands).

- [ ] **Step 8: Commit** — `git add aps-mcp-extension && git commit -m "feat: process model tools with auto BPMN layout"`

---

### Task 5: Form model tools + form reference resource

Deliverable: `create_form_model`/`update_form_model` create/version APS forms from form-definition JSON, with validation, plus an MCP resource documenting field types and how a user task references a form.

**Files:**
- Create: `.../bean/mcp/tools/FormTools.java`
- Create: `.../bean/mcp/McpReference.java` (registers an MCP resource)
- Create: `aps-mcp-extension/src/main/resources/mcp/form-and-task-reference.md`
- Modify: `ApsModelGateway.java`, `ApsModelGatewayImpl.java`
- Test: `.../tools/FormToolsTest.java`, `.../aps/FormModelIT.java`

**Interfaces:**
- Consumes: `ApsModelGateway`, `ApsMcpServer` (resource registration).
- Produces (added to the port): `ModelSummary createFormModel(String name, String descriptionOrNull, String formJson)` and `ModelSummary updateFormModel(long id, String formJson, String commentOrNull)`.

- [ ] **Step 1: Confirm the real form-reference shape** — export one modeler-made process from 25.2.3 (`get_model` EDITOR_JSON on a seeded process that has a form) and record, in `form-and-task-reference.md`, the exact attribute the modeler writes to link a user task to a form (form reference by model id, per the design — confirm, don't assume). This is the task's one factual lookup; the reference file quotes it verbatim.

- [ ] **Step 2: Write failing tests** — `FormToolsTest` (fake gateway): `create_form_model_forwards_json()`; `create_rejects_non_json()` → `isError`; `create_rejects_unknown_field_type()` (form JSON with `"type":"bogus"`) → `isError` naming supported types; `update_requires_id()`.

- [ ] **Step 3: Run, verify fail** — Run: `cd aps-mcp-extension && mvn -q -Dtest=FormToolsTest test`. Expected: FAIL.

- [ ] **Step 4: Implement tools + adapter + resource** — `FormTools` validates JSON parses and every field `type` is in the supported set (from the reference file) before calling the gateway. Adapter: `createFormModel`/`updateFormModel` build `FormSaveRepresentation` and call `ApiEditorFormResource.saveForm` (and `validateModel`), mapping APS `ValidationErrorRepresentation`s to the error text. `McpReference` registers `form-and-task-reference.md` as an MCP resource so the agent can read it.

- [ ] **Step 5: Run unit tests, verify pass** — Run: `cd aps-mcp-extension && mvn -q -Dtest=FormToolsTest test`. Expected: PASS.

- [ ] **Step 6: Integration test** — `FormModelIT` (`APS_IT=1`): create a form with text + required field; assert success and `get_model` FORM_JSON contains the fields; update adds a field; assert version incremented.

- [ ] **Step 7: Run IT** — Run: rebuild/redeploy, then `APS_IT=1 mvn -q -Dtest=FormModelIT test`. Expected: PASS.

- [ ] **Step 8: Commit** — `git add aps-mcp-extension && git commit -m "feat: form model tools and form/task reference resource"`

---

### Task 6: App definition tools (create, update, publish)

Deliverable: an app can be created from process model ids, updated, and published so its processes are startable by the calling user.

**Files:**
- Create: `.../bean/mcp/tools/AppTools.java`
- Modify: `ApsModelGateway.java`, `ApsModelGatewayImpl.java`
- Test: `.../tools/AppToolsTest.java`, `.../aps/AppDefinitionIT.java`

**Interfaces:**
- Consumes: `ApsModelGateway`.
- Produces (added to the port): `ModelSummary createAppDefinition(String name, String descriptionOrNull, String iconOrNull, String themeOrNull, List<Long> processModelIds)`; `ModelSummary updateAppDefinition(long id, String nameOrNull, String descriptionOrNull, List<Long> processModelIdsOrNull)`; `PublishResult publishAppDefinition(long id, String commentOrNull, boolean deployToUser)` where `PublishResult` is `(long appId, boolean deployed, String message)`.

- [ ] **Step 1: Write failing tests** — `AppToolsTest` (fake gateway): `create_app_forwards_process_ids()`; `publish_defaults_deployToUser_true()`; `publish_reports_error_for_unknown_process()` — fake throws APS-style error → `isError` result carrying the message; `update_app_changes_process_list()`.

- [ ] **Step 2: Run, verify fail** — Run: `cd aps-mcp-extension && mvn -q -Dtest=AppToolsTest test`. Expected: FAIL.

- [ ] **Step 3: Implement tools + adapter** — `AppTools` builds `create_app_definition`, `update_app_definition`, `publish_app_definition` specs. Adapter: create/update build an `AppDefinitionSaveRepresentation` referencing the process models and call the editor `AppDefinitionResource` save; `publishAppDefinition` calls `ApiAppDefinitionResource.publishAppDefinition(id, new AppDefinitionPublishRepresentation(comment, force))`; when `deployToUser`, then call `ApiRuntimeAppDefinitionsResource.deployAppDefinitions(RuntimeAppDefinitionSaveRepresentation)` for the current user so the app lands on their page. Verify signatures against jars.

- [ ] **Step 4: Run unit tests, verify pass** — Run: `cd aps-mcp-extension && mvn -q -Dtest=AppToolsTest test`. Expected: PASS.

- [ ] **Step 5: Integration test** — `AppDefinitionIT` (`APS_IT=1`): create a process (Task 4 path), create an app referencing it, publish with `deployToUser=true`; assert the app appears in `ApiRuntimeAppDefinitionsResource.getAppDefinitions()` for the user; then publish referencing a bogus process id and assert a clean error, no partial deploy.

- [ ] **Step 6: Run IT** — Run: rebuild/redeploy, then `APS_IT=1 mvn -q -Dtest=AppDefinitionIT test`. Expected: PASS.

- [ ] **Step 7: Commit** — `git add aps-mcp-extension && git commit -m "feat: app definition tools (create, update, publish)"`

---

### Task 7: End-to-end flow + client docs

Deliverable: one integration test builds a full process+form+app via the MCP tools and verifies it is startable; a README documents client setup.

**Files:**
- Create: `.../src/test/java/com/activiti/extension/EndToEndIT.java`
- Create: `README.md`
- Create: `docs/client-setup.md`

**Interfaces:**
- Consumes: all tools from Tasks 3–6.

- [ ] **Step 1: Write the e2e test** — `EndToEndIT` (`APS_IT=1`): over the live MCP endpoint — `create_form_model` → `create_process_model` (BPMN whose user task references that form by id, per the Task 5 reference) → `create_app_definition` → `publish_app_definition`; assert each step ok and the app is listed for the user; assert `list_models` shows all three.

- [ ] **Step 2: Run, verify fail then pass** — Run: `APS_IT=1 mvn -q -Dtest=EndToEndIT test` before wiring confirms any gap; after rebuild/redeploy expect PASS.

- [ ] **Step 3: Write docs** — `README.md`: what it is, build, image, compose override command, run the Keycloak client + smoke scripts. `docs/client-setup.md`: the `.mcp.json` block (`type: http`, `url: http://localhost:8080/activiti-app/api/mcp`, `headersHelper: scripts/mcp-auth-headers.sh`), required env vars, and the 5-minute-token / auto-reconnect note.

- [ ] **Step 4: Commit** — `git add aps-mcp-extension docs README.md && git commit -m "test: end-to-end MCP flow and client setup docs"`
