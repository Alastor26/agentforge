package com.aistreaming.agentforge;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:sqlite:file:app_context_test?mode=memory&cache=shared",
    "spring.jpa.hibernate.ddl-auto=create-drop"
})
class AgentForgeApplicationTests {

    @Test
    void contextLoads() {
        // Verifies that the Spring application context starts successfully.
    }
}
