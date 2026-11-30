package com.cobranza.debtor.dto;

import com.cobranza.debtor.model.ObligationStatus;
import com.cobranza.debtor.model.PaymentObligation;
import com.cobranza.debtor.model.RiskProfile;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public class ObligationDtos {

    public record ObligationRequest(
            @NotNull(message = "El ID del deudor es obligatorio")
            Long debtorId,
            @NotBlank(message = "El concepto de pago es obligatorio")
            String concept,
            @NotNull(message = "El monto es obligatorio")
            @DecimalMin(value = "0.01", message = "El monto debe ser mayor a cero")
            BigDecimal amount,
            String currency,
            @NotNull(message = "La fecha de vencimiento es obligatoria")
            LocalDate dueDate,
            ObligationStatus status,
            String notes
    ) {
    }

    public record ObligationResponse(
            Long id,
            Long debtorId,
            String debtorName,
            String debtorTelegramChatId,
            RiskProfile debtorRiskProfile,
            Integer debtorPreferredHour,
            String concept,
            BigDecimal amount,
            String currency,
            LocalDate dueDate,
            ObligationStatus status,
            Instant paidAt,
            String notes,
            Instant createdAt,
            Instant updatedAt
    ) {
        public static ObligationResponse from(PaymentObligation o) {
            return new ObligationResponse(
                    o.getId(),
                    o.getDebtor().getId(),
                    o.getDebtor().getFullName(),
                    o.getDebtor().getTelegramChatId(),
                    o.getDebtor().getRiskProfile(),
                    o.getDebtor().getPreferredContactHour(),
                    o.getConcept(),
                    o.getAmount(),
                    o.getCurrency(),
                    o.getDueDate(),
                    o.getStatus(),
                    o.getPaidAt(),
                    o.getNotes(),
                    o.getCreatedAt(),
                    o.getUpdatedAt()
            );
        }
    }

    public record ExtendRequest(
            LocalDate newDueDate,
            Integer extraDays,
            String reason
    ) {
    }

    public record DebtorBehaviorSummary(
            Long debtorId,
            String fullName,
            RiskProfile currentRiskProfile,
            long totalObligations,
            long paidCount,
            long pendingCount,
            long overdueCount,
            BigDecimal totalPendingAmount
    ) {
    }
}
