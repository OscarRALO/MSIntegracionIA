package com.cobranza.dashboard.client;

import com.cobranza.dashboard.dto.DashboardDtos.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Component
public class PlatformGatewayClient {

    private static final Logger log = LoggerFactory.getLogger(PlatformGatewayClient.class);

    private final RestClient debtorClient;
    private final RestClient aiClient;
    private final RestClient trackingClient;
    private final RestClient telegramClient;
    private final RestClient reminderClient;

    public PlatformGatewayClient(@Value("${services.debtor-url:http://localhost:8081}") String debtorUrl,
                                 @Value("${services.ai-url:http://localhost:8082}") String aiUrl,
                                 @Value("${services.tracking-url:http://localhost:8083}") String trackingUrl,
                                 @Value("${services.telegram-url:http://localhost:8084}") String telegramUrl,
                                 @Value("${services.reminder-url:http://localhost:8085}") String reminderUrl) {
        this.debtorClient = RestClient.builder().baseUrl(debtorUrl).build();
        this.aiClient = RestClient.builder().baseUrl(aiUrl).build();
        this.trackingClient = RestClient.builder().baseUrl(trackingUrl).build();
        this.telegramClient = RestClient.builder().baseUrl(telegramUrl).build();
        this.reminderClient = RestClient.builder().baseUrl(reminderUrl).build();
    }

    public List<ServiceHealthView> getServicesHealth() {
        return List.of(
                new ServiceHealthView("debtor-service (8081)", isHealthy(debtorClient)),
                new ServiceHealthView("ai-service (8082)", isHealthy(aiClient)),
                new ServiceHealthView("tracking-service (8083)", isHealthy(trackingClient)),
                new ServiceHealthView("telegram-service (8084)", isHealthy(telegramClient)),
                new ServiceHealthView("reminder-service (8085)", isHealthy(reminderClient))
        );
    }

    private boolean isHealthy(RestClient client) {
        try {
            String res = client.get().uri("/actuator/health").retrieve().body(String.class);
            return res != null && res.contains("UP");
        } catch (Exception ex) {
            return false;
        }
    }

    // --- Debtors ---

    public List<DebtorView> findDebtors(String search) {
        try {
            String uri = (search == null || search.isBlank()) ? "/api/debtors" : "/api/debtors?search=" + search.trim();
            List<DebtorView> res = debtorClient.get().uri(uri).retrieve().body(new ParameterizedTypeReference<>() {
            });
            return res != null ? res : List.of();
        } catch (Exception ex) {
            log.warn("Error consultando deudores: {}", ex.getMessage());
            return List.of();
        }
    }

    public Optional<DebtorView> findDebtor(Long id) {
        try {
            return Optional.ofNullable(debtorClient.get().uri("/api/debtors/{id}", id).retrieve().body(DebtorView.class));
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    public void saveDebtor(Long id,
                           String fullName,
                           String documentNumber,
                           String email,
                           String phone,
                           String telegramChatId,
                           String riskProfile,
                           Integer preferredContactHour,
                           String notes) {
        Map<String, Object> body = new HashMap<>();
        body.put("fullName", fullName);
        body.put("documentNumber", documentNumber);
        body.put("email", email);
        body.put("phone", phone);
        body.put("telegramChatId", telegramChatId);
        body.put("riskProfile", riskProfile != null && !riskProfile.isBlank() ? riskProfile : "MODERADO");
        body.put("preferredContactHour", preferredContactHour != null ? preferredContactHour : 9);
        body.put("notes", notes);
        body.put("active", true);

        if (id == null) {
            debtorClient.post().uri("/api/debtors").contentType(MediaType.APPLICATION_JSON).body(body).retrieve().toBodilessEntity();
        } else {
            debtorClient.put().uri("/api/debtors/{id}", id).contentType(MediaType.APPLICATION_JSON).body(body).retrieve().toBodilessEntity();
        }
    }

    public void deleteDebtor(Long id) {
        debtorClient.delete().uri("/api/debtors/{id}", id).retrieve().toBodilessEntity();
    }

    public Optional<BehaviorAnalysisView> analyzeAndApplyDebtorBehavior(Long debtorId) {
        try {
            BehaviorSummaryView summary = debtorClient.get()
                    .uri("/api/debtors/{id}/behavior-summary", debtorId)
                    .retrieve()
                    .body(BehaviorSummaryView.class);
            if (summary == null) {
                return Optional.empty();
            }

            DebtorCountsView counts = new DebtorCountsView(debtorId, 0, 0);
            try {
                DebtorCountsView fetched = trackingClient.get()
                        .uri("/api/tracking/debtors/{id}/counts", debtorId)
                        .retrieve()
                        .body(DebtorCountsView.class);
                if (fetched != null) {
                    counts = fetched;
                }
            } catch (Exception ignored) {
            }

            Map<String, Object> aiReq = new HashMap<>();
            aiReq.put("debtorId", summary.debtorId());
            aiReq.put("fullName", summary.fullName());
            aiReq.put("currentRiskProfile", summary.currentRiskProfile());
            aiReq.put("totalObligations", summary.totalObligations());
            aiReq.put("paidCount", summary.paidCount());
            aiReq.put("pendingCount", summary.pendingCount());
            aiReq.put("overdueCount", summary.overdueCount());
            aiReq.put("totalPendingAmount", summary.totalPendingAmount());
            aiReq.put("sentNotificationsCount", counts.outboundCount());
            aiReq.put("inboundRepliesCount", counts.inboundCount());

            BehaviorAnalysisView analysis = aiClient.post()
                    .uri("/api/ai/analyze-behavior")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(aiReq)
                    .retrieve()
                    .body(BehaviorAnalysisView.class);

            if (analysis != null) {
                debtorClient.patch()
                        .uri("/api/debtors/{id}/risk", debtorId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of(
                                "riskProfile", analysis.recommendedRiskProfile(),
                                "preferredContactHour", analysis.optimalContactHour()
                        ))
                        .retrieve()
                        .toBodilessEntity();
            }
            return Optional.ofNullable(analysis);
        } catch (Exception ex) {
            log.warn("Error analizando comportamiento de debtorId={}: {}", debtorId, ex.getMessage());
            return Optional.empty();
        }
    }

    // --- Obligations ---

    public List<ObligationView> findObligations(String status, Long debtorId) {
        try {
            StringBuilder uri = new StringBuilder("/api/obligations?");
            if (status != null && !status.isBlank()) {
                uri.append("status=").append(status).append("&");
            }
            if (debtorId != null) {
                uri.append("debtorId=").append(debtorId);
            }
            List<ObligationView> res = debtorClient.get().uri(uri.toString()).retrieve().body(new ParameterizedTypeReference<>() {
            });
            return res != null ? res : List.of();
        } catch (Exception ex) {
            log.warn("Error consultando obligaciones: {}", ex.getMessage());
            return List.of();
        }
    }

    public void createObligation(Long debtorId, String concept, BigDecimal amount, String currency, LocalDate dueDate, String notes) {
        Map<String, Object> body = new HashMap<>();
        body.put("debtorId", debtorId);
        body.put("concept", concept);
        body.put("amount", amount);
        body.put("currency", currency != null && !currency.isBlank() ? currency : "USD");
        body.put("dueDate", dueDate);
        body.put("notes", notes);
        debtorClient.post().uri("/api/obligations").contentType(MediaType.APPLICATION_JSON).body(body).retrieve().toBodilessEntity();
    }

    public void markObligationPaid(Long id) {
        debtorClient.post().uri("/api/obligations/{id}/pay", id).retrieve().toBodilessEntity();
        reconcileReminders();
    }

    public void extendObligation(Long id, int extraDays, String reason) {
        debtorClient.post().uri("/api/obligations/{id}/extend", id)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("extraDays", extraDays, "reason", reason))
                .retrieve()
                .toBodilessEntity();
        reconcileReminders();
    }

    public void deleteObligation(Long id) {
        debtorClient.delete().uri("/api/obligations/{id}", id).retrieve().toBodilessEntity();
    }

    public int refreshOverdue() {
        try {
            Map<String, Integer> res = debtorClient.post().uri("/api/obligations/refresh-overdue")
                    .retrieve().body(new ParameterizedTypeReference<>() {
                    });
            return res != null ? res.getOrDefault("updatedCount", 0) : 0;
        } catch (Exception ex) {
            return 0;
        }
    }

    // --- Reminders & Rules ---

    public List<ReminderView> findReminders(String status) {
        try {
            String uri = (status == null || status.isBlank()) ? "/api/reminders" : "/api/reminders?status=" + status;
            List<ReminderView> res = reminderClient.get().uri(uri).retrieve().body(new ParameterizedTypeReference<>() {
            });
            return res != null ? res : List.of();
        } catch (Exception ex) {
            return List.of();
        }
    }

    public void createReminder(Long obligationId, String phase, LocalDateTime scheduledFor, String customMessage) {
        Map<String, Object> body = new HashMap<>();
        body.put("obligationId", obligationId);
        body.put("phase", phase != null && !phase.isBlank() ? phase : "PERSONALIZADO");
        body.put("scheduledFor", scheduledFor);
        body.put("customMessage", customMessage);
        reminderClient.post().uri("/api/reminders").contentType(MediaType.APPLICATION_JSON).body(body).retrieve().toBodilessEntity();
    }

    public void updateReminder(Long id, LocalDateTime scheduledFor, String generatedMessage) {
        Map<String, Object> body = new HashMap<>();
        body.put("scheduledFor", scheduledFor);
        body.put("generatedMessage", generatedMessage);
        reminderClient.put().uri("/api/reminders/{id}", id).contentType(MediaType.APPLICATION_JSON).body(body).retrieve().toBodilessEntity();
    }

    public void generateReminderAiDraft(Long id) {
        reminderClient.post().uri("/api/reminders/{id}/generate-ai", id).retrieve().toBodilessEntity();
    }

    public ReminderView sendReminderNow(Long id) {
        return reminderClient.post().uri("/api/reminders/{id}/send-now", id).retrieve().body(ReminderView.class);
    }

    public void cancelReminder(Long id) {
        reminderClient.post().uri("/api/reminders/{id}/cancel", id).retrieve().toBodilessEntity();
    }

    public void deleteReminder(Long id) {
        reminderClient.delete().uri("/api/reminders/{id}", id).retrieve().toBodilessEntity();
    }

    public Map<String, Integer> syncReminders() {
        try {
            Map<String, Integer> res = reminderClient.post().uri("/api/reminders/sync").retrieve().body(new ParameterizedTypeReference<>() {
            });
            return res != null ? res : Map.of();
        } catch (Exception ex) {
            return Map.of();
        }
    }

    public int processDueReminders() {
        try {
            Map<String, Integer> res = reminderClient.post().uri("/api/reminders/process-due").retrieve().body(new ParameterizedTypeReference<>() {
            });
            return res != null ? res.getOrDefault("processedCount", 0) : 0;
        } catch (Exception ex) {
            return 0;
        }
    }

    public void reconcileReminders() {
        try {
            reminderClient.post().uri("/api/reminders/reconcile-status").retrieve().toBodilessEntity();
        } catch (Exception ignored) {
        }
    }

    public List<ReminderRuleView> findRules() {
        try {
            List<ReminderRuleView> res = reminderClient.get().uri("/api/reminder-rules").retrieve().body(new ParameterizedTypeReference<>() {
            });
            return res != null ? res : List.of();
        } catch (Exception ex) {
            return List.of();
        }
    }

    public void createRule(String name, String phase, Integer daysOffset, Integer defaultHour, String description) {
        Map<String, Object> body = new HashMap<>();
        body.put("name", name);
        body.put("phase", phase);
        body.put("daysOffset", daysOffset);
        body.put("defaultHour", defaultHour);
        body.put("enabled", true);
        body.put("description", description);
        reminderClient.post().uri("/api/reminder-rules").contentType(MediaType.APPLICATION_JSON).body(body).retrieve().toBodilessEntity();
    }

    public void toggleRule(Long id) {
        reminderClient.patch().uri("/api/reminder-rules/{id}/toggle", id).retrieve().toBodilessEntity();
    }

    // --- Tracking, AI & Telegram ---

    public List<TrackingLogView> findTrackingLogs(String direction, String status) {
        try {
            StringBuilder uri = new StringBuilder("/api/tracking/logs?");
            if (direction != null && !direction.isBlank()) {
                uri.append("direction=").append(direction).append("&");
            }
            if (status != null && !status.isBlank()) {
                uri.append("status=").append(status);
            }
            List<TrackingLogView> res = trackingClient.get().uri(uri.toString()).retrieve().body(new ParameterizedTypeReference<>() {
            });
            return res != null ? res : List.of();
        } catch (Exception ex) {
            return List.of();
        }
    }

    public TrackingSummaryView getTrackingSummary() {
        try {
            TrackingSummaryView summary = trackingClient.get().uri("/api/tracking/summary").retrieve().body(TrackingSummaryView.class);
            return summary != null ? summary : TrackingSummaryView.empty();
        } catch (Exception ex) {
            return TrackingSummaryView.empty();
        }
    }

    public Optional<AiStatusView> getAiStatus() {
        try {
            return Optional.ofNullable(aiClient.get().uri("/api/ai/status").retrieve().body(AiStatusView.class));
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    public List<AiLogView> getAiLogs() {
        try {
            List<AiLogView> res = aiClient.get().uri("/api/ai/logs").retrieve().body(new ParameterizedTypeReference<>() {
            });
            return res != null ? res : List.of();
        } catch (Exception ex) {
            return List.of();
        }
    }

    public Optional<BotStatusView> getBotStatus() {
        try {
            return Optional.ofNullable(telegramClient.get().uri("/api/telegram/status").retrieve().body(BotStatusView.class));
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    public Optional<SimulateResponseView> simulateTelegramIncoming(String chatId, String username, String text) {
        try {
            Map<String, Object> body = new HashMap<>();
            body.put("chatId", chatId);
            body.put("username", username);
            body.put("text", text);
            return Optional.ofNullable(telegramClient.post()
                    .uri("/api/telegram/simulate-incoming")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(SimulateResponseView.class));
        } catch (Exception ex) {
            log.warn("Error simulando mensaje Telegram: {}", ex.getMessage());
            return Optional.empty();
        }
    }
}
