#!/usr/bin/env bash
# Extract the APS jars the extension compiles against (system scope) from the
# process-services image into aps-mcp-extension/aps-libs/ (git-ignored).
set -euo pipefail
IMAGE="${APS_IMAGE:-alfresco/process-services:25.2.3}"
DEST="$(cd "$(dirname "$0")/.." && pwd)/aps-mcp-extension/aps-libs"
mkdir -p "$DEST"
LIB=/usr/local/tomcat/webapps/activiti-app/WEB-INF/lib
JARS="activiti-app-logic-25.2.3.jar activiti-app-rest-25.2.3.jar activiti-app-model-25.2.3.jar activiti-app-data-25.2.3.jar activiti-engine-8.1.7.jar activiti-bpmn-model-8.1.7.jar activiti-bpmn-converter-8.1.7.jar activiti-bpmn-layout-8.1.7.jar editor-bpmn-json-converter-25.2.3.jar activiti5-engine-25.2.3.jar jgraphx-4.2.2.jar"
cid=$(docker create "$IMAGE")
trap 'docker rm "$cid" >/dev/null 2>&1 || true' EXIT
for j in $JARS; do docker cp "$cid:$LIB/$j" "$DEST/$j"; done
echo "Extracted $(ls "$DEST" | wc -l | tr -d ' ') jars to $DEST"
