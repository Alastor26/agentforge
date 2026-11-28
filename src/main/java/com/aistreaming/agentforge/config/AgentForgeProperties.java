package com.aistreaming.agentforge.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Type-safe binding for {@code agentforge.*} settings in {@code application.properties}.
 */
@Component
@ConfigurationProperties(prefix = "agentforge")
@Data
public class AgentForgeProperties {

    private String workspace;
    private String outputDir;
    private String assetsDir;
    private String configDir;
    private int maxAgentRetries = 3;
    private int agentTimeoutSeconds = 120;
}
