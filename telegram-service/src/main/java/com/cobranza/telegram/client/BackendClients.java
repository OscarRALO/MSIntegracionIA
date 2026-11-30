package com.cobranza.telegram.client;

import com.cobranza.telegram.dto.TelegramDtos.AiReplyResult;
import com.cobranza.telegram.dto.TelegramDtos.DebtorDto;
import com.cobranza.telegram.dto.TelegramDtos.ObligationDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Component
public class BackendClients {

    private static final Logger log = LoggerFactory.getLogger(BackendClients.class);

    private final RestClient debtorClient;
    private final RestClient aiClient;
    private final RestClient trackingClient;
    private final RestClient reminderClient;

    public BackendClients(@Value("${services.debtor-url:http://localhost:8081}") String debtorUrl,
                          @Value("${services.ai-url:http://localhost:8082}") String aiUrl,
                          @Value("${services.tracking-url:http://localhost:8083}") String trackingUrl,
                          @Value("${services.reminder-url:http://localhost:8085}") String reminderUrl) {
        this.debtorClient = RestClient.builder().baseUrl(debtorUrl).build();
        this.aiClient = RestClient.builder().baseUrl(aiUrl).build();
        this.trackingClient = RestClient.builder().baseUrl(trackingUrl).build();
        this.reminderClient = RestClient.builder().baseUrl(reminderUrl).build();
    }

    public Optional<DebtorDto> linkTelegram(String linkCode, String chatId, String username) {
        try {
            Map<String, Object> payload = new HashMap<>();
            payload.put("linkCode", linkCode);
            payload.put("chatId", chatId);
            if (username != null) {
                payload.put("username", username);
            }
            DebtorDto debtor = debtorClient.post()
                    .uri("/api/debtors/link-telegram")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(DebtorDto.class);
            return Optional.ofNullable(debtor);
        } catch (Exception ex) {
            log.warn("Error vinculando Telegram code={}: {}", linkCode, ex.getMessage());
            return Optional.empty();
        }
    }

    public Optional<DebtorDto> findDebtorByChatId(String chatId) {
        try {
            DebtorDto debtor = debtorClient.get()
                    .uri("/api/debtors/by-chat/{chatId}", chatId)
                    .retrieve()
                    .body(DebtorDto.class);
            return Optional.ofNullable(debtor);
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    public List<ObligationDto> findObligationsByDebtor(Long debtorId) {
        try {
            List<ObligationDto> list = debtorClient.get()
                    .uri("/api/obligations?debtorId={id}", debtorId)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {
                    });
            return list != null ? list : List.of();
        } catch (Exception ex) {
            log.warn("Error consultando obligaciones de debtorId={}: {}", debtorId, ex.getMessage());
            return List.of();
        }
    }

    public boolean markObligationPaid(Long obligationId) {
        try {
            debtorClient.post()
                    .uri("/api/obligations/{id}/pay", obligationId)
                    .retrieve()
                    .toBodilessEntity();
            reconcileReminders();
            return true;
        } catch (Exception ex) {
            log.warn("Error marcando obligación {} como pagada: {}", obligationId, ex.getMessage());
            return false;
        }
    }

    public Optional<ObligationDto> extendObligation(Long obligationId, int extraDays, String reason) {
        try {
            ObligationDto dto = debtorClient.post()
                    .uri("/api/obligations/{id}/extend", obligationId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("extraDays", extraDays, "reason", reason))
                    .retrieve()
                    .body(ObligationDto.class);
            reconcileReminders();
            return Optional.ofNullable(dto);
        } catch (Exception ex) {
            log.warn("Error prorrogando obligación {}: {}", obligationId, ex.getMessage());
            return Optional.empty();
        }
    }

    public AiReplyResult analyzeReply(Long debtorId, String debtorName, String message, String obligationsSummary) {
        try {
            Map<String, Object> payload = new HashMap<>();
            payload.put("debtorId", debtorId);
            payload.put("debtorName", debtorName);
            payload.put("customerMessage", message);
            payload.put("activeObligationsSummary", obligationsSummary);
            AiReplyResult res = aiClient.post()
                    .uri("/api/ai/analyze-reply")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(AiReplyResult.class);
            if (res != null) {
                return res;
            }
        } catch (Exception ex) {
            log.warn("Error consultando ai-service para respuesta: {}", ex.getMessage());
        }
        return new AiReplyResult("OTRO", null, null,
                "Gracias por tu mensaje, " + debtorName + ". Puedes usar /estado para ver tus pagos.", false);
    }

    public void logTracking(Long debtorId,
                            String debtorName,
                            Long obligationId,
                            String chatId,
                            String direction,
                            String status,
                            String content,
                            String error,
                            boolean aiGenerated,
                            String detectedIntent,
                            Long telegramMessageId) {
        try {
            Map<String, Object> payload = new HashMap<>();
            payload.put("debtorId", debtorId);
            payload.put("debtorName", debtorName);
            payload.put("obligationId", obligationId);
            payload.put("telegramChatId", chatId);
            payload.put("channel", "TELEGRAM");
            payload.put("direction", direction);
            payload.put("status", status);
            payload.put("messageContent", content);
            payload.put("errorMessage", error);
            payload.put("aiGenerated", aiGenerated);
            payload.put("detectedIntent", detectedIntent);
            payload.put("telegramMessageId", telegramMessageId);

            trackingClient.post()
                    .uri("/api/tracking/logs")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception ex) {
            log.warn("No se pudo registrar tracking log: {}", ex.getMessage());
        }
    }

    private void reconcileReminders() {
        try {
            reminderClient.post()
                    .uri("/api/reminders/reconcile-status")
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception ignored) {
        }
    }
}
