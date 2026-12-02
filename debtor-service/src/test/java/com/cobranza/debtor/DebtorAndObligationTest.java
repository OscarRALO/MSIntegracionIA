package com.cobranza.debtor;

import com.cobranza.debtor.config.DataSeeder;
import com.cobranza.debtor.model.Debtor;
import com.cobranza.debtor.model.ObligationStatus;
import com.cobranza.debtor.model.PaymentObligation;
import com.cobranza.debtor.repository.DebtorRepository;
import com.cobranza.debtor.repository.PaymentObligationRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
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

    @Autowired
    private DebtorRepository debtors;

    @Autowired
    private PaymentObligationRepository obligations;

    @Test
    @Transactional
    void supplementsExistingDemoDataAndExposesExactlyThreeSeededObligationsPerClient() throws Exception {
        ZoneId lima = ZoneId.of("America/Lima");
        LocalDate today = LocalDate.now(lima);
        Debtor existing = new Debtor();
        existing.setFullName("Ana Lucía Mendoza");
        existing.setDocumentNumber("1001234567");
        existing.setLinkCode("PAY-1001");
        existing.setTelegramChatId("demo-chat");
        debtors.save(existing);

        PaymentObligation previousPayment = new PaymentObligation();
        previousPayment.setDebtor(existing);
        previousPayment.setConcept("Cuota Mensual Servicio Cloud - Abril");
        previousPayment.setAmount(new BigDecimal("120.00"));
        previousPayment.setDueDate(today.minusDays(30));
        previousPayment.setStatus(ObligationStatus.PAGADO);
        Instant paymentDate = today.minusDays(31).atStartOfDay(lima).toInstant();
        previousPayment.setPaidAt(paymentDate);
        obligations.save(previousPayment);

        DataSeeder seeder = new DataSeeder(debtors, obligations);
        seeder.run();
        seeder.run();

        for (int number = 1001; number <= 1008; number++) {
            Debtor debtor = debtors.findByLinkCodeIgnoreCase("PAY-" + number).orElseThrow();
            mockMvc.perform(get("/api/obligations").param("debtorId", debtor.getId().toString()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(3))
                    .andExpect(jsonPath("$[0].paidAt").exists())
                    .andExpect(jsonPath("$[1].paidAt").exists())
                    .andExpect(jsonPath("$[2].paidAt").doesNotExist());
        }
        assertThat(debtors.findByLinkCodeIgnoreCase("PAY-1001").orElseThrow().getTelegramChatId()).isEqualTo("demo-chat");
        assertThat(obligations.findById(previousPayment.getId()).orElseThrow().getPaidAt()).isEqualTo(paymentDate);
        Debtor late = debtors.findByLinkCodeIgnoreCase("PAY-1006").orElseThrow();
        List<PaymentObligation> lateHistory = obligations.findByDebtorIdWithDebtor(late.getId());
        assertThat(lateHistory.subList(0, 2)).allSatisfy(item ->
                assertThat(item.getPaidAt().atZone(lima).toLocalDate()).isAfter(item.getDueDate()));
    }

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
