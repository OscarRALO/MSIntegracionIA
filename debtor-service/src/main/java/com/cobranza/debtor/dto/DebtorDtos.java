package com.cobranza.debtor.dto;

import com.cobranza.debtor.model.Debtor;
import com.cobranza.debtor.model.RiskProfile;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

import java.time.Instant;

public class DebtorDtos {

    public record DebtorRequest(
            @NotBlank(message = "El nombre completo es obligatorio")
            String fullName,
            @NotBlank(message = "El número de documento es obligatorio")
            String documentNumber,
            @Email(message = "El correo electrónico no es válido")
            String email,
            String phone,
            String telegramChatId,
            String telegramUsername,
            RiskProfile riskProfile,
            @Min(0) @Max(23)
            Integer preferredContactHour,
            String notes,
            Boolean active
    ) {
    }

    public record DebtorResponse(
            Long id,
            String fullName,
            String documentNumber,
            String email,
            String phone,
            String telegramChatId,
            String telegramUsername,
            String linkCode,
            RiskProfile riskProfile,
            Integer preferredContactHour,
            String notes,
            boolean active,
            Instant createdAt,
            Instant updatedAt
    ) {
        public static DebtorResponse from(Debtor d) {
            return new DebtorResponse(
                    d.getId(),
                    d.getFullName(),
                    d.getDocumentNumber(),
                    d.getEmail(),
                    d.getPhone(),
                    d.getTelegramChatId(),
                    d.getTelegramUsername(),
                    d.getLinkCode(),
                    d.getRiskProfile(),
                    d.getPreferredContactHour(),
                    d.getNotes(),
                    d.isActive(),
                    d.getCreatedAt(),
                    d.getUpdatedAt()
            );
        }
    }

    public record LinkTelegramRequest(
            @NotBlank String linkCode,
            @NotBlank String chatId,
            String username
    ) {
    }

    public record UpdateRiskRequest(
            RiskProfile riskProfile,
            @Min(0) @Max(23) Integer preferredContactHour
    ) {
    }
}
