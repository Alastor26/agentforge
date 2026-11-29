package com.aistreaming.agentforge;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * AgentForge — AI Streaming Platform
 *
 * Entry point for the AI-powered streaming ecosystem.
 * Coordinates multi-agent workflows for stream production and broadcasting.
 */
@SpringBootApplication
@EnableScheduling
public class AgentForgeApplication {

    private static final Logger log = LoggerFactory.getLogger(AgentForgeApplication.class);

    public static void main(String[] args) {
        SpringApplication.run(AgentForgeApplication.class, args);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        log.info("==========================================================");
        log.info("  AgentForge — AI Streaming Platform");
        log.info("  Status: READY");
        log.info("  Version: 0.1.0-SNAPSHOT");
        log.info("==========================================================");
        log.info("Platform initialized. Awaiting stream configuration.");
    }
}
