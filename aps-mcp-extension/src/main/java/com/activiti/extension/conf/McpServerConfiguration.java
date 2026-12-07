package com.activiti.extension.conf;

import com.activiti.extension.bean.mcp.ApsMcpServer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Builds the {@link ApsMcpServer} as a Spring bean.
 *
 * <p>APS scans {@code com.activiti.extension.conf} for engine/bean configuration, so this class is
 * picked up automatically when the extension JAR is on the APS classpath.
 */
@Configuration
public class McpServerConfiguration {

    @Bean
    public ApsMcpServer apsMcpServer() {
        return new ApsMcpServer();
    }
}
