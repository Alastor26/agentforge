package com.aistreaming.agentforge.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:sqlite:file:controller_test?mode=memory&cache=shared",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class StreamControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void healthAndCoreReadEndpointsReturnValidJson() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.application").value("AgentForge"))
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.ffmpegAvailable").value(true));

        mockMvc.perform(get("/api/scenes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5));

        mockMvc.perform(get("/api/characters"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].characterId").value("homeboy-main"));

        mockMvc.perform(get("/api/streams/preview-now").param("durationMinutes", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sceneProfileId").isNotEmpty())
                .andExpect(jsonPath("$.recommendedTitle").isNotEmpty())
                .andExpect(jsonPath("$.hashtags").isArray());

        mockMvc.perform(get("/api/audio/library"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }
}
