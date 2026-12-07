# Custom APS image: base process-services + the MCP extension JAR.
FROM alfresco/process-services:25.2.3
ARG JAR=aps-mcp-extension/target/aps-mcp-extension-0.1.0.jar
COPY ${JAR} /usr/local/tomcat/webapps/activiti-app/WEB-INF/lib/
