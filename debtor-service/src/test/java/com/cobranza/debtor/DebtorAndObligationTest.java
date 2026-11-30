package com.cobranza.debtor;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class DebtorAndObligationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void fullDebtorAndObligationLifecycle() throws Exception {
        String debtorPayload = """
                {
                  "fullName": "Pedro Prueba",
                  "documentNumber": "99887766",
                  "email": "pedro@ejemplo.com",
                  "phone": "3001234567",
                  "riskProfile": "MODERADO",
                  "preferredContactHour": 10
                }
                """;

        MvcResult createdDebtor = mockMvc.perform(post("/api/debtors")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(debtorPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fullName").value("Pedro Prueba"))
                .andExpect(jsonPath("$.linkCode").exists())
                .andReturn();

        JsonNode debtorNode = objectMapper.readTree(createdDebtor.getResponse().getContentAsString());
        long debtorId = debtorNode.get("id").asLong();
        String linkCode = debtorNode.get("linkCode").asText();

        mockMvc.perform(post("/api/debtors/link-telegram")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"linkCode": "%s", "chatId": "555999", "username": "pedro_tg"}
                                """.formatted(linkCode)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.telegramChatId").value("555999"));

        String obligationPayload = """
                {
                  "debtorId": %d,
                  "concept": "Factura Test",
                  "amount": 250.00,
                  "currency": "USD",
                  "dueDate": "2026-12-15"
                }
                """.formatted(debtorId);

        MvcResult createdOb = mockMvc.perform(post("/api/obligations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(obligationPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDIENTE"))
                .andReturn();

        long obligationId = objectMapper.readTree(createdOb.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(post("/api/obligations/{id}/pay", obligationId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAGADO"));

        mockMvc.perform(get("/api/debtors/{id}/behavior-summary", debtorId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paidCount").value(1));
    }
}
