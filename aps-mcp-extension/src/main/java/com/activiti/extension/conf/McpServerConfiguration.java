package com.activiti.extension.conf;

import com.activiti.extension.bean.mcp.ApsMcpServer;
import com.activiti.extension.bean.mcp.McpReference;
import com.activiti.extension.bean.mcp.aps.ApsModelGateway;
import com.activiti.extension.bean.mcp.aps.ApsModelGatewayImpl;
import com.activiti.extension.bean.mcp.tools.AppTools;
import com.activiti.extension.bean.mcp.tools.FormTools;
import com.activiti.extension.bean.mcp.tools.ProcessTools;
import com.activiti.extension.bean.mcp.tools.ReadTools;
import com.activiti.service.editor.AlfrescoAppDefinitionService;
import com.activiti.service.editor.ModelInternalService;
import com.activiti.service.runtime.AlfrescoRuntimeAppDefinitionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Builds the {@link ApsMcpServer}, its {@link ApsModelGateway} adapter, and registers the MCP
 * tools.
 *
 * <p>APS scans {@code com.activiti.extension.conf} for configuration, so this class is picked up
 * automatically when the extension JAR is on the APS classpath. {@link ModelInternalService} is a
 * root-context APS bean, so the gateway autowires cleanly here.
 */
@Configuration
public class McpServerConfiguration {

    private final ApsMcpServer apsMcpServer;
    private final ApsModelGateway apsModelGateway;

    @Autowired
    public McpServerConfiguration(
            ModelInternalService modelService,
            AlfrescoAppDefinitionService appDefinitionService,
            AlfrescoRuntimeAppDefinitionService runtimeAppDefinitionService) {
        this.apsMcpServer = new ApsMcpServer();
        this.apsModelGateway =
                new ApsModelGatewayImpl(
                        modelService, appDefinitionService, runtimeAppDefinitionService);
        ReadTools.specifications(apsModelGateway).forEach(apsMcpServer::addTool);
        ProcessTools.specifications(apsModelGateway).forEach(apsMcpServer::addTool);
        FormTools.specifications(apsModelGateway).forEach(apsMcpServer::addTool);
        AppTools.specifications(apsModelGateway).forEach(apsMcpServer::addTool);
        McpReference.register(apsMcpServer);
    }

    @Bean
    public ApsMcpServer apsMcpServer() {
        return apsMcpServer;
    }

    @Bean
    public ApsModelGateway apsModelGateway() {
        return apsModelGateway;
    }
}
