---
name: activiti-bpm-forms
description: "Trigger: Activiti/APS process, BPMN, form, app definition, publish app via the aps MCP server. Build and version APS BPMN processes, forms, and apps."
license: Apache-2.0
metadata:
  author: "horelvis"
  version: "1.0"
---

## Activation Contract

Use when creating or evolving Alfresco Process Services (APS 25.2.3) BPMN
processes, forms, or app definitions through the `aps` MCP server (endpoint
`/activiti-app/api/enterprise/mcp`). Every tool runs as the authenticated APS
user. Not for Alfresco Content Services (ACS) repository extensions — use
`alfresco-acs` for those.

## Hard Rules

- Create the form BEFORE the process that uses it; a user task links to a form
  by the form's **model id**, returned by `create_form_model`.
- Link a user task via the editor-JSON property `formreference`:
  `{ "id": <formModelId>, "name": "<label>" }`. Prefer it over the legacy
  `formkeydefinition`.
- Every user task needs an assignee. For the starter use
  `activiti:assignee="$INITIATOR"`.
- Form `type` values must come from the supported list (see references); an
  unknown type is rejected. Each field needs non-empty `id`, `name`, `type`.
- Do not hand-author `<bpmndi>` diagram XML — omit layout and the server
  generates it on create/update.
- `publish_app_definition` publishes and (when `deployToUser`, default true)
  deploys the app to the caller; verify the process parses before publishing.

## Decision Gates

| Goal | Tool |
|------|------|
| List process/form/app models | `list_models` (`type`: process/form/app, `name` filter) |
| Read a definition | `get_model` (`format`: bpmn, form_json, app_json, editor_json) |
| New/version a process | `create_process_model` (name, key, description, bpmnXml) / `update_process_model` (id, bpmnXml, comment) |
| New/version a form | `create_form_model` (name, description, formJson) / `update_form_model` (id, formJson, comment) |
| Bundle processes into an app | `create_app_definition` (name, description, icon, theme, processModelIds) / `update_app_definition` |
| Publish + deploy an app | `publish_app_definition` (id, comment, deployToUser) |

## Execution Steps

1. `create_form_model` with a `{ "fields": [...] }` JSON; capture the id.
2. Author BPMN with a unique `process id`/`key`; set the user task's
   `formreference.id` to that form id and its assignee.
3. `create_process_model`; capture the id.
4. `create_app_definition` with `processModelIds: [<processId>]`; capture id.
5. `publish_app_definition` with that id; confirm `deployed=true`.

## Output Contract

Report each created/updated model id and version, the app publish/deploy
result, and any validation error returned by a tool (fix and retry, never
invent field types or ids).

## References

- `references/form-and-task-reference.md` — supported field types and the
  `formreference` link, verbatim from APS 25.2.3 source.
