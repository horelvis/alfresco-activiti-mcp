# aps MCP tools — arguments reference

Endpoint: `/activiti-app/api/enterprise/mcp`. Every call runs as the
authenticated APS user.

## Read

| Tool | Arguments |
|------|-----------|
| `list_models` | `type` (optional: `process` / `form` / `app`), `name` (optional filter) |
| `get_model` | `id`, `format` (`bpmn` / `form_json` / `app_json` / `editor_json`) |

## Process

| Tool | Arguments |
|------|-----------|
| `create_process_model` | `name`, `key`, `description`, `bpmnXml` |
| `update_process_model` | `id`, `bpmnXml`, `comment` |

Omit `<bpmndi>` diagram layout — the server auto-generates it on create/update.

## Form

| Tool | Arguments |
|------|-----------|
| `create_form_model` | `name`, `description`, `formJson` |
| `update_form_model` | `id`, `formJson`, `comment` |

`formJson` is a `{ "fields": [...] }` object. See
[`form-and-task-reference.md`](form-and-task-reference.md) for supported field
types and the `formreference` link.

## App

| Tool | Arguments |
|------|-----------|
| `create_app_definition` | `name`, `description`, `icon`, `theme`, `processModelIds` |
| `update_app_definition` | `id`, `name`, `description`, `processModelIds` |
| `publish_app_definition` | `id`, `comment`, `deployToUser` (default `true`) |

`publish_app_definition` publishes and, when `deployToUser`, deploys the app to
the caller. Confirm the process parses before publishing.
