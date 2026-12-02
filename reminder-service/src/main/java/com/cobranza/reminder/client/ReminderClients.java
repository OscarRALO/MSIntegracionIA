package com.cobranza.reminder.client;

import com.cobranza.reminder.dto.ReminderDtos.AiMessageResponse;
import com.cobranza.reminder.dto.ReminderDtos.BehaviorAnalysisRequest;
import com.cobranza.reminder.dto.ReminderDtos.BehaviorAnalysisResponse;
import com.cobranza.reminder.dto.ReminderDtos.InteractionCounts;
import com.cobranza.reminder.dto.ReminderDtos.ObligationDto;
import com.cobranza.reminder.dto.ReminderDtos.TelegramReply;
import com.cobranza.reminder.dto.ReminderDtos.TelegramSendResponse;
import com.cobranza.reminder.model.PaymentReminder;
import com.cobranza.reminder.model.ReminderPhase;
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
public class ReminderClients {

    private static final Logger log = LoggerFactory.getLogger(ReminderClients.class);

    private final RestClient debtorClient;
    private final RestClient aiClient;
    private final RestClient telegramClient;
    private final RestClient trackingClient;

    public ReminderClients(@Value("${services.debtor-url:http://localhost:8081}") String debtorUrl,
                           @Value("${services.ai-url:http://localhost:8082}") String aiUrl,
                           @Value("${services.tracking-url:http://localhost:8083}") String trackingUrl,
                           @Value("${services.telegram-url:http://localhost:8084}") String telegramUrl) {
        this.debtorClient = RestClient.builder().baseUrl(debtorUrl).build();
        this.aiClient = RestClient.builder().baseUrl(aiUrl).build();
        this.trackingClient = RestClient.builder().baseUrl(trackingUrl).build();
        this.telegramClient = RestClient.builder().baseUrl(telegramUrl).build();
    }

    public Optional<List<ObligationDto>> fetchAllObligations() {
        try {
            List<ObligationDto> list = debtorClient.get()
                    .uri("/api/obligations")
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {
                    });
            return Optional.ofNullable(list);
        } catch (Exception ex) {
            log.warn("No se pudieron consultar obligaciones: {}", ex.getMessage());
            return Optional.empty();
        }
    }

    public InteractionCounts fetchInteractionCounts(Long debtorId) {
        try {
            InteractionCounts counts = trackingClient.get()
                    .uri("/api/tracking/debtors/{id}/counts", debtorId)
                    .retrieve().body(InteractionCounts.class);
            if (counts != null) {
                return counts;
            }
        } catch (Exception ex) {
            log.warn("No se pudo consultar el historial de interacciones del cliente {}", debtorId);
        }
        return new InteractionCounts(0, 0);
    }

    public List<TelegramReply> fetchRecentReplies(Long debtorId) {
        try {
            List<TelegramReply> replies = trackingClient.get()
                    .uri("/api/tracking/logs?debtorId={id}&direction=INBOUND&status=RECEIVED&limit=20", debtorId)
                    .retrieve().body(new ParameterizedTypeReference<>() {});
            if (replies != null) {
                return replies.stream().limit(20).toList();
            }
        } catch (Exception ex) {
            log.warn("No se pudo consultar el horario de respuestas del cliente {}", debtorId);
        }
        return List.of();
    }

    public Optional<BehaviorAnalysisResponse> analyzeBehavior(BehaviorAnalysisRequest request) {
        try {
            return Optional.ofNullable(aiClient.post()
                    .uri("/api/ai/analyze-behavior")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve().body(BehaviorAnalysisResponse.class));
        } catch (Exception ex) {
            log.warn("No se pudo analizar el comportamiento del cliente {}", request.debtorId());
            return Optional.empty();
        }
    }

    public Optional<ObligationDto> fetchObligationById(Long obligationId) {
        try {
            ObligationDto dto = debtorClient.get()
                    .uri("/api/obligations/{id}", obligationId)
                    .retrieve()
                    .body(ObligationDto.class);
            return Optional.ofNullable(dto);
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    public AiMessageResponse generateAiMessage(PaymentReminder reminder, ObligationDto obligation) {
        try {
            Map<String, Object> payload = new HashMap<>();
            payload.put("debtorId", reminder.getDebtorId());
            payload.put("debtorName", reminder.getDebtorName());
            String plannedRisk = reminder.getStrategyRiskProfile();
            payload.put("riskProfile", plannedRisk != null ? plannedRisk
                    : obligation != null ? obligation.debtorRiskProfile() : "MODERADO");
            Integer hour = obligation != null ? obligation.debtorPreferredHour() : null;
            payload.put("preferredContactHour", plannedRisk != null ? Integer.valueOf(reminder.getScheduledFor().getHour()) : hour);
            payload.put("obligationId", reminder.getObligationId());
            payload.put("concept", reminder.getConcept());
            payload.put("amount", reminder.getAmount());
            payload.put("currency", reminder.getCurrency());
            payload.put("dueDate", reminder.getDueDate());
            payload.put("obligationStatus", obligation != null ? obligation.status() : "PENDIENTE");
            payload.put("reminderPhase", reminder.getPhase().name());
            payload.put("previousAttempts", reminder.getAttempts());

            AiMessageResponse res = aiClient.post()
                    .uri("/api/ai/generate-message")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(AiMessageResponse.class);
            if (res != null && res.message() != null && !res.message().isBlank()) {
                return res;
            }
        } catch (Exception ex) {
            log.warn("Error invocando ai-service para reminderId={}: {}", reminder.getId(), ex.getMessage());
        }

        boolean overdue = reminder.getPhase() == ReminderPhase.MORA_TEMPRANA
                || reminder.getPhase() == ReminderPhase.MORA_CRITICA;
        String detail = overdue ? "sigue pendiente desde su vencimiento del" : "vence el";
        String fallback = "Hola %s, tu compromiso '%s' por %s %s %s %s. Puedes consultar los detalles con /estado."
                .formatted(reminder.getDebtorName(), reminder.getConcept(), reminder.getCurrency(),
                        reminder.getAmount(), detail, reminder.getDueDate());
        return new AiMessageResponse(fallback, overdue ? "RECORDATORIO_FORMAL" : "AMIGABLE",
                reminder.getScheduledFor().getHour(), "Plantilla de respaldo local", false, "LOCAL_FALLBACK");
    }

    public TelegramSendResponse sendTelegram(String chatId, String message) {
        try {
            TelegramSendResponse res = telegramClient.post()
                    .uri("/api/telegram/send")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("chatId", chatId, "message", message))
                    .retrieve()
                    .body(TelegramSendResponse.class);
            if (res != null) {
                return res;
            }
            return new TelegramSendResponse(false, null, "Respuesta vacía de telegram-service");
        } catch (Exception ex) {
            return new TelegramSendResponse(false, null, ex.getMessage());
        }
    }

    public void logTracking(PaymentReminder reminder,
                            String chatId,
                            String status,
                            String content,
                            String error,
                            boolean aiGenerated,
                            Long telegramMessageId) {
        try {
            Map<String, Object> payload = new HashMap<>();
            payload.put("reminderId", reminder.getId());
            payload.put("debtorId", reminder.getDebtorId());
            payload.put("debtorName", reminder.getDebtorName());
            payload.put("obligationId", reminder.getObligationId());
            payload.put("telegramChatId", chatId);
            payload.put("channel", "TELEGRAM");
            payload.put("direction", "OUTBOUND");
            payload.put("status", status);
            payload.put("messageContent", content);
            payload.put("errorMessage", error);
            payload.put("aiGenerated", aiGenerated);
            payload.put("telegramMessageId", telegramMessageId);

            trackingClient.post()
                    .uri("/api/tracking/logs")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception ex) {
            log.warn("Error registrando tracking para reminderId={}: {}", reminder.getId(), ex.getMessage());
        }
    }
}
