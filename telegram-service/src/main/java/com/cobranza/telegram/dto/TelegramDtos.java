package com.cobranza.telegram.dto;

import jakarta.validation.constraints.NotBlank;

import java.math.BigDecimal;
import java.time.LocalDate;

public class TelegramDtos {

    public record SendMessageRequest(
            @NotBlank String chatId,
            @NotBlank String message
    ) {
    }

    public record SendMessageResponse(
            boolean success,
            Long telegramMessageId,
            String errorMessage
    ) {
    }

    public record SimulateIncomingRequest(
            @NotBlank String chatId,
            String username,
            @NotBlank String text
    ) {
    }

    public record SimulateIncomingResponse(
            String chatId,
            String incomingText,
            String botReply,
            String detectedIntent
    ) {
    }

    public record BotStatusResponse(
            boolean tokenConfigured,
            boolean pollingEnabled,
            String botUsername,
            long lastUpdateOffset
    ) {
    }

    public record DebtorDto(
            Long id,
            String fullName,
            String documentNumber,
            String telegramChatId,
            String linkCode,
            String riskProfile
    ) {
    }

    public record ObligationDto(
            Long id,
            Long debtorId,
            String debtorName,
            String concept,
            BigDecimal amount,
            String currency,
            LocalDate dueDate,
            String status
    ) {
    }

    public record AiReplyResult(
            String intent,
            Integer requestedExtensionDays,
            Long mentionedObligationId,
            String suggestedReply,
            boolean usedGemini
    ) {
    }
}
