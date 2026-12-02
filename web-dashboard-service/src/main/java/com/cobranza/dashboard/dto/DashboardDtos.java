package com.cobranza.dashboard.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;

public class DashboardDtos {

    public record DebtorView(
            Long id,
            String fullName,
            String documentNumber,
            String email,
            String phone,
            String telegramChatId,
            String telegramUsername,
            String linkCode,
            String riskProfile,
            Integer preferredContactHour,
            String notes,
            boolean active
    ) {
    }

    public record ObligationView(
            Long id,
            Long debtorId,
            String debtorName,
            String debtorTelegramChatId,
            String debtorRiskProfile,
            Integer debtorPreferredHour,
            String concept,
            BigDecimal amount,
            String currency,
            LocalDate dueDate,
            String status,
            Instant paidAt,
            String notes
    ) {
    }

    public record BehaviorSummaryView(
            Long debtorId,
            String fullName,
            String currentRiskProfile,
            long totalObligations,
            long paidCount,
            long pendingCount,
            long overdueCount,
            BigDecimal totalPendingAmount
    ) {
    }

    public record BehaviorAnalysisView(
            String recommendedRiskProfile,
            Integer optimalContactHour,
            String recommendedFrequency,
            String summary,
            boolean usedGemini,
            String provider
    ) {
    }

    public record ReminderView(
            Long id,
            Long debtorId,
            String debtorName,
            String telegramChatId,
            Long obligationId,
            String concept,
            BigDecimal amount,
            String currency,
            LocalDate dueDate,
            String phase,
            LocalDateTime scheduledFor,
            String status,
            String generatedMessage,
            String aiRecommendation,
            String strategySummary,
            int attempts,
            Instant lastSentAt,
            String lastError
    ) {
    }

    public record ReminderRuleView(
            Long id,
            String name,
            String phase,
            Integer daysOffset,
            Integer defaultHour,
            boolean enabled,
            String description
    ) {
    }

    public record TrackingLogView(
            Long id,
            Long reminderId,
            Long debtorId,
            String debtorName,
            Long obligationId,
            String telegramChatId,
            String channel,
            String direction,
            String status,
            String messageContent,
            String errorMessage,
            boolean aiGenerated,
            String detectedIntent,
            Long telegramMessageId,
            Instant createdAt
    ) {
    }

    public record TrackingSummaryView(
            long totalLogs,
            long sentCount,
            long failedCount,
            long inboundRepliesCount,
            long aiGeneratedCount,
            Map<String, Long> intentBreakdown
    ) {
        public static TrackingSummaryView empty() {
            return new TrackingSummaryView(0, 0, 0, 0, 0, Map.of());
        }
    }

    public record DebtorCountsView(
            Long debtorId,
            long outboundCount,
            long inboundCount
    ) {
    }

    public record AiStatusView(
            boolean geminiConfigured,
            String model
    ) {
    }

    public record AiLogView(
            Long id,
            String operationType,
            Long debtorId,
            Long obligationId,
            String provider,
            boolean usedGemini,
            String promptSummary,
            String responseOutput,
            String errorDetail,
            Instant createdAt
    ) {
    }

    public record BotStatusView(
            boolean tokenConfigured,
            boolean pollingEnabled,
            String botUsername,
            long lastUpdateOffset
    ) {
    }

    public record SimulateResponseView(
            String chatId,
            String incomingText,
            String botReply,
            String detectedIntent
    ) {
    }

    public record ServiceHealthView(
            String name,
            boolean up
    ) {
    }
}
