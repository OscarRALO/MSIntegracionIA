package com.cobranza.tracking;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class TrackingControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void recordsAndSummarizesNotifications() throws Exception {
        mockMvc.perform(post("/api/tracking/logs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "debtorId": 1,
                                  "debtorName": "Carlos Rojas",
                                  "obligationId": 3,
                                  "telegramChatId": "777",
                                  "direction": "OUTBOUND",
                                  "status": "SENT",
                                  "messageContent": "Recordatorio de pago",
                                  "aiGenerated": true
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SENT"));

        mockMvc.perform(get("/api/tracking/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sentCount").value(1))
                .andExpect(jsonPath("$.aiGeneratedCount").value(1));
    }
}
