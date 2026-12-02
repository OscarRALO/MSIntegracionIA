package com.cobranza.reminder.dto;

import com.cobranza.reminder.model.PaymentReminder;
import com.cobranza.reminder.model.ReminderPhase;
import com.cobranza.reminder.model.ReminderRule;
import com.cobranza.reminder.model.ReminderStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;

public class ReminderDtos {

    public record CreateReminderRequest(
            @NotNull Long obligationId,
            ReminderPhase phase,
            @NotNull LocalDateTime scheduledFor,
            String customMessage
    ) {
    }

    public record UpdateReminderRequest(
            @NotNull LocalDateTime scheduledFor,
            ReminderStatus status,
            String generatedMessage
    ) {
    }

    public record ReminderResponse(
            Long id,
            Long debtorId,
            String debtorName,
            String telegramChatId,
            Long obligationId,
            String concept,
            BigDecimal amount,
            String currency,
            LocalDate dueDate,
            ReminderPhase phase,
            LocalDateTime scheduledFor,
            ReminderStatus status,
            String generatedMessage,
            String aiRecommendation,
            String strategySummary,
            int attempts,
            Instant lastSentAt,
            String lastError,
            Instant createdAt,
            Instant updatedAt
    ) {
        public static ReminderResponse from(PaymentReminder r) {
            return new ReminderResponse(
                    r.getId(),
                    r.getDebtorId(),
                    r.getDebtorName(),
                    r.getTelegramChatId(),
                    r.getObligationId(),
                    r.getConcept(),
                    r.getAmount(),
                    r.getCurrency(),
                    r.getDueDate(),
                    r.getPhase(),
                    r.getScheduledFor(),
                    r.getStatus(),
                    r.getGeneratedMessage(),
                    r.getAiRecommendation(),
                    r.getStrategySummary(),
                    r.getAttempts(),
                    r.getLastSentAt(),
                    r.getLastError(),
                    r.getCreatedAt(),
                    r.getUpdatedAt()
            );
        }
    }

    public record ReminderRuleRequest(
            @NotBlank String name,
            @NotNull ReminderPhase phase,
            @NotNull Integer daysOffset,
            @Min(7) @Max(21) Integer defaultHour,
            Boolean enabled,
            String description
    ) {
    }

    public record ReminderRuleResponse(
            Long id,
            String name,
            ReminderPhase phase,
            Integer daysOffset,
            Integer defaultHour,
            boolean enabled,
            String description
    ) {
        public static ReminderRuleResponse from(ReminderRule r) {
            return new ReminderRuleResponse(
                    r.getId(),
                    r.getName(),
                    r.getPhase(),
                    r.getDaysOffset(),
                    r.getDefaultHour(),
                    r.isEnabled(),
                    r.getDescription()
            );
        }
    }

    public record ObligationDto(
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
            Instant paidAt
    ) {
    }

    public enum Frequency {
        BAJA, MEDIA, ALTA
    }

    public record BehaviorAnalysisRequest(
            Long debtorId, String fullName, String currentRiskProfile,
            long totalObligations, long paidCount, long pendingCount, long overdueCount,
            BigDecimal totalPendingAmount, long sentNotificationsCount, long inboundRepliesCount,
            long recentPaidCount, long recentLateCount, Integer preferredContactHour, Integer commonReplyHour
    ) {
    }

    public record BehaviorAnalysisResponse(
            String recommendedRiskProfile, Integer optimalContactHour, Frequency recommendedFrequency,
            String summary, String provider
    ) {
    }

    public record InteractionCounts(long outboundCount, long inboundCount) {
    }

    public record TelegramReply(Instant createdAt) {
    }

    public record AiMessageResponse(
            String message,
            String recommendedTone,
            Integer recommendedContactHour,
            String strategyNote,
            boolean usedGemini,
            String provider
    ) {
    }

    public record TelegramSendResponse(
            boolean success,
            Long telegramMessageId,
            String errorMessage
    ) {
    }
}
