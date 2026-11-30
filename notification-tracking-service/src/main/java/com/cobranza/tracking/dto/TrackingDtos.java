package com.cobranza.tracking.dto;

import com.cobranza.tracking.model.NotificationDirection;
import com.cobranza.tracking.model.NotificationLog;
import com.cobranza.tracking.model.NotificationStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.Map;

public class TrackingDtos {

    public record CreateTrackingLogRequest(
            Long reminderId,
            Long debtorId,
            String debtorName,
            Long obligationId,
            String telegramChatId,
            String channel,
            @NotNull NotificationDirection direction,
            @NotNull NotificationStatus status,
            @NotBlank String messageContent,
            String errorMessage,
            boolean aiGenerated,
            String detectedIntent,
            Long telegramMessageId
    ) {
    }

    public record TrackingLogResponse(
            Long id,
            Long reminderId,
            Long debtorId,
            String debtorName,
            Long obligationId,
            String telegramChatId,
            String channel,
            NotificationDirection direction,
            NotificationStatus status,
            String messageContent,
            String errorMessage,
            boolean aiGenerated,
            String detectedIntent,
            Long telegramMessageId,
            Instant createdAt
    ) {
        public static TrackingLogResponse from(NotificationLog log) {
            return new TrackingLogResponse(
                    log.getId(),
                    log.getReminderId(),
                    log.getDebtorId(),
                    log.getDebtorName(),
                    log.getObligationId(),
                    log.getTelegramChatId(),
                    log.getChannel(),
                    log.getDirection(),
                    log.getStatus(),
                    log.getMessageContent(),
                    log.getErrorMessage(),
                    log.isAiGenerated(),
                    log.getDetectedIntent(),
                    log.getTelegramMessageId(),
                    log.getCreatedAt()
            );
        }
    }

    public record TrackingSummaryResponse(
            long totalLogs,
            long sentCount,
            long failedCount,
            long inboundRepliesCount,
            long aiGeneratedCount,
            Map<String, Long> intentBreakdown
    ) {
    }

    public record DebtorInteractionCounts(
            Long debtorId,
            long outboundCount,
            long inboundCount
    ) {
    }
}
