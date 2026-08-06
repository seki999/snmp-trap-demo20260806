package com.example.monitoring;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** REST 受信から JPA 保存、Thymeleaf 表示までのアプリ内経路を確認する。 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TrapFlowIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Test
    void storesPostAndRendersTrap() throws Exception {
        String json = """
                {"trapOid":"1.3.6.1.4.1.99999.0.2","trapName":"temperatureHighTrap",
                 "deviceId":"iot-001","deviceName":"Temperature Sensor",
                 "eventType":"TEMPERATURE_HIGH","severity":"WARNING","temperature":85.5,
                 "message":"Temperature exceeded threshold","eventTime":"2026-08-06T13:00:00"}
                """;

        mockMvc.perform(post("/api/traps").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isCreated());
        mockMvc.perform(get("/traps"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("temperatureHighTrap")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("TEMPERATURE_HIGH")));
    }

    @Test
    void rejectsMissingRequiredFields() throws Exception {
        mockMvc.perform(post("/api/traps").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deviceId\":\"iot-001\"}"))
                .andExpect(status().isBadRequest());
    }
}
