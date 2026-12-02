package com.cobranza.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;

public class AiDtos {

    public record GenerateMessageRequest(
            Long debtorId,
            @NotBlank String debtorName,
            String riskProfile,
            Integer preferredContactHour,
            Long obligationId,
            @NotBlank String concept,
            @NotNull BigDecimal amount,
            String currency,
            @NotNull LocalDate dueDate,
            String obligationStatus,
            String reminderPhase,
            Integer previousAttempts
    ) {
    }

    public record GenerateMessageResponse(
            String message,
            String recommendedTone,
            Integer recommendedContactHour,
            String strategyNote,
            boolean usedGemini,
            String provider
    ) {
    }

    public record BehaviorAnalysisRequest(
            @NotNull Long debtorId,
            @NotBlank String fullName,
            String currentRiskProfile,
            long totalObligations,
            long paidCount,
            long pendingCount,
            long overdueCount,
            BigDecimal totalPendingAmount,
            long sentNotificationsCount,
            long inboundRepliesCount,
            long recentPaidCount,
            long recentLateCount,
            Integer preferredContactHour,
            Integer commonReplyHour
    ) {
    }

    public enum Frequency {
        BAJA, MEDIA, ALTA
    }

    public record BehaviorAnalysisResponse(
            String recommendedRiskProfile,
            Integer optimalContactHour,
            Frequency recommendedFrequency,
            String summary,
            boolean usedGemini,
            String provider
    ) {
    }

    public record ReplyAnalysisRequest(
            Long debtorId,
            @NotBlank String debtorName,
            @NotBlank String customerMessage,
            String activeObligationsSummary
    ) {
    }

    public record ReplyAnalysisResponse(
            String intent,
            Integer requestedExtensionDays,
            Long mentionedObligationId,
            String suggestedReply,
            boolean usedGemini,
            String provider
    ) {
    }

    public record AiStatusResponse(
            boolean geminiConfigured,
            String model
    ) {
    }
}
