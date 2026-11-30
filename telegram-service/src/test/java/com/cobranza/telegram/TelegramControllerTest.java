package com.cobranza.telegram;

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
class TelegramControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void respondsToStartCommandAndReportsStatus() throws Exception {
        mockMvc.perform(get("/api/telegram/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenConfigured").value(false));

        mockMvc.perform(post("/api/telegram/simulate-incoming")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "chatId": "9001",
                                  "username": "testuser",
                                  "text": "/start"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.detectedIntent").value("START"));
    }
}
