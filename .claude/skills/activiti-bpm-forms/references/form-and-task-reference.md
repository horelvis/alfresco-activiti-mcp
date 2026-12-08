# APS forms and how a user task references one

Values below are quoted verbatim from APS 25.2.3
(`com.activiti.editor.constants.StencilConstants`,
`com.activiti.model.editor.form.FormFieldTypes`). Do not invent other values.

## Linking a user task to a form

In a process model's editor (stencil) JSON, a user task links to a form through
the property **`formreference`** (constant `PROPERTY_FORM_REFERENCE`), an object:

```json
"formreference": { "id": 1234, "name": "My form" }
```

`id` is the APS **model id** of a form model (the id returned by
`create_form_model`). This is the supported link in 25.2.3; prefer it over the
legacy BPMN form key `formkeydefinition` (`PROPERTY_FORMKEY`).

Workflow: `create_form_model` first, take the returned id, then set
`formreference.id` to it on the user task in the BPMN/editor JSON.

## Form definition JSON

A form definition is a JSON object with a `fields` array (fields may be nested
inside `container` / `group` fields, which carry their own `fields`). Each field
is an object with at least:

- `id` — stable field key
- `name` — label shown to the user
- `type` — one of the supported field types below
- `required` — boolean (optional)

```json
{ "fields": [
  { "id": "fullName", "name": "Full name", "type": "text", "required": true },
  { "id": "amount",   "name": "Amount",    "type": "amount" }
] }
```

## Supported field `type` values (verbatim)

`text`, `multi-line-text`, `integer`, `amount`, `date`, `datetime`, `boolean`,
`radio-buttons`, `dropdown`, `typeahead`, `upload`, `select-folder`, `document`,
`group`, `readonly`, `readonly-text`, `people`, `functional-group`,
`dynamic-table`, `hyperlink`, `container`.
