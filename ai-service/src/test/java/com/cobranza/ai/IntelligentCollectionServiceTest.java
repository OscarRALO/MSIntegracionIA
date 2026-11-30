package com.cobranza.ai;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class IntelligentCollectionServiceTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void generatesMessageAndClassifiesReplyWithoutGeminiKey() throws Exception {
        mockMvc.perform(post("/api/ai/generate-message")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "debtorId": 1,
                                  "debtorName": "Ana Mendoza",
                                  "riskProfile": "PUNTUAL",
                                  "preferredContactHour": 9,
                                  "obligationId": 1,
                                  "concept": "Servicio Cloud",
                                  "amount": 120.00,
                                  "currency": "USD",
                                  "dueDate": "2026-12-20"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.provider").value("FALLBACK_RULES"));

        mockMvc.perform(post("/api/ai/analyze-reply")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "debtorId": 1,
                                  "debtorName": "Ana Mendoza",
                                  "customerMessage": "Hola, ya realicé la transferencia del pago"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intent").value("CONFIRMA_PAGO"));
    }
}
