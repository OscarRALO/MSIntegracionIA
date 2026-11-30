package com.cobranza.debtor.service;

import com.cobranza.debtor.dto.ObligationDtos.DebtorBehaviorSummary;
import com.cobranza.debtor.dto.ObligationDtos.ExtendRequest;
import com.cobranza.debtor.dto.ObligationDtos.ObligationRequest;
import com.cobranza.debtor.dto.ObligationDtos.ObligationResponse;
import com.cobranza.debtor.exception.GlobalExceptionHandler.NotFoundException;
import com.cobranza.debtor.model.Debtor;
import com.cobranza.debtor.model.ObligationStatus;
import com.cobranza.debtor.model.PaymentObligation;
import com.cobranza.debtor.repository.PaymentObligationRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@Service
@Transactional
public class ObligationManagementService {

    private final PaymentObligationRepository obligationRepository;
    private final DebtorManagementService debtorService;

    public ObligationManagementService(PaymentObligationRepository obligationRepository,
                                       DebtorManagementService debtorService) {
        this.obligationRepository = obligationRepository;
        this.debtorService = debtorService;
    }

    @Transactional(readOnly = true)
    public List<ObligationResponse> findAll(ObligationStatus status, Long debtorId) {
        List<PaymentObligation> obligations;
        if (debtorId != null) {
            obligations = obligationRepository.findByDebtorIdWithDebtor(debtorId);
        } else {
            obligations = obligationRepository.findAllWithDebtor();
        }
        return obligations.stream()
                .filter(o -> status == null || o.getStatus() == status)
                .map(ObligationResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ObligationResponse> findActive() {
        return obligationRepository.findByStatusInWithDebtor(
                        List.of(ObligationStatus.PENDIENTE, ObligationStatus.VENCIDO, ObligationStatus.PRORROGA))
                .stream()
                .map(ObligationResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public ObligationResponse findById(Long id) {
        return ObligationResponse.from(getObligationEntity(id));
    }

    public ObligationResponse create(ObligationRequest request) {
        Debtor debtor = debtorService.getDebtorEntity(request.debtorId());
        PaymentObligation obligation = new PaymentObligation();
        obligation.setDebtor(debtor);
        obligation.setConcept(request.concept().trim());
        obligation.setAmount(request.amount());
        obligation.setCurrency(request.currency() != null && !request.currency().isBlank() ? request.currency().trim() : "USD");
        obligation.setDueDate(request.dueDate());
        ObligationStatus status = request.status();
        if (status == null) {
            status = request.dueDate().isBefore(LocalDate.now())
                    ? ObligationStatus.VENCIDO
                    : ObligationStatus.PENDIENTE;
        }
        obligation.setStatus(status);
        obligation.setNotes(request.notes());
        return ObligationResponse.from(obligationRepository.save(obligation));
    }

    public ObligationResponse update(Long id, ObligationRequest request) {
        PaymentObligation obligation = getObligationEntity(id);
        if (!obligation.getDebtor().getId().equals(request.debtorId())) {
            obligation.setDebtor(debtorService.getDebtorEntity(request.debtorId()));
        }
        obligation.setConcept(request.concept().trim());
        obligation.setAmount(request.amount());
        if (request.currency() != null && !request.currency().isBlank()) {
            obligation.setCurrency(request.currency().trim());
        }
        obligation.setDueDate(request.dueDate());
        if (request.status() != null) {
            obligation.setStatus(request.status());
            if (request.status() == ObligationStatus.PAGADO && obligation.getPaidAt() == null) {
                obligation.setPaidAt(Instant.now());
            }
        }
        obligation.setNotes(request.notes());
        return ObligationResponse.from(obligationRepository.save(obligation));
    }

    public ObligationResponse markAsPaid(Long id) {
        PaymentObligation obligation = getObligationEntity(id);
        obligation.setStatus(ObligationStatus.PAGADO);
        obligation.setPaidAt(Instant.now());
        return ObligationResponse.from(obligationRepository.save(obligation));
    }

    public ObligationResponse extendDueDate(Long id, ExtendRequest request) {
        PaymentObligation obligation = getObligationEntity(id);
        LocalDate targetDate = request != null && request.newDueDate() != null
                ? request.newDueDate()
                : obligation.getDueDate().plusDays(request != null && request.extraDays() != null ? request.extraDays() : 3);
        obligation.setDueDate(targetDate);
        obligation.setStatus(ObligationStatus.PRORROGA);
        if (request != null && request.reason() != null && !request.reason().isBlank()) {
            String prefix = obligation.getNotes() != null ? obligation.getNotes() + " | " : "";
            obligation.setNotes(prefix + "Prórroga: " + request.reason());
        }
        return ObligationResponse.from(obligationRepository.save(obligation));
    }

    public void delete(Long id) {
        PaymentObligation obligation = getObligationEntity(id);
        obligationRepository.delete(obligation);
    }

    @Scheduled(fixedDelay = 300_000)
    public int refreshOverdueObligations() {
        List<PaymentObligation> overdue = obligationRepository.findByStatusAndDueDateBefore(
                ObligationStatus.PENDIENTE, LocalDate.now());
        overdue.forEach(o -> o.setStatus(ObligationStatus.VENCIDO));
        if (!overdue.isEmpty()) {
            obligationRepository.saveAll(overdue);
        }
        return overdue.size();
    }

    @Transactional(readOnly = true)
    public DebtorBehaviorSummary getDebtorSummary(Long debtorId) {
        Debtor debtor = debtorService.getDebtorEntity(debtorId);
        List<PaymentObligation> obligations = obligationRepository.findByDebtorIdWithDebtor(debtorId);
        long paid = obligations.stream().filter(o -> o.getStatus() == ObligationStatus.PAGADO).count();
        long pending = obligations.stream().filter(o -> o.getStatus() == ObligationStatus.PENDIENTE || o.getStatus() == ObligationStatus.PRORROGA).count();
        long overdue = obligations.stream().filter(o -> o.getStatus() == ObligationStatus.VENCIDO || o.getStatus() == ObligationStatus.INCUMPLIDO).count();
        BigDecimal totalPending = obligations.stream()
                .filter(o -> o.getStatus() != ObligationStatus.PAGADO)
                .map(PaymentObligation::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return new DebtorBehaviorSummary(
                debtor.getId(),
                debtor.getFullName(),
                debtor.getRiskProfile(),
                obligations.size(),
                paid,
                pending,
                overdue,
                totalPending
        );
    }

    private PaymentObligation getObligationEntity(Long id) {
        return obligationRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Obligación de pago no encontrada con id: " + id));
    }
}
