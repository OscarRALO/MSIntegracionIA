package com.cobranza.debtor.service;

import com.cobranza.debtor.dto.DebtorDtos.DebtorRequest;
import com.cobranza.debtor.dto.DebtorDtos.DebtorResponse;
import com.cobranza.debtor.dto.DebtorDtos.LinkTelegramRequest;
import com.cobranza.debtor.dto.DebtorDtos.UpdateRiskRequest;
import com.cobranza.debtor.exception.GlobalExceptionHandler.BusinessException;
import com.cobranza.debtor.exception.GlobalExceptionHandler.NotFoundException;
import com.cobranza.debtor.model.Debtor;
import com.cobranza.debtor.model.RiskProfile;
import com.cobranza.debtor.repository.DebtorRepository;
import com.cobranza.debtor.repository.PaymentObligationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional
public class DebtorManagementService {

    private final DebtorRepository debtorRepository;
    private final PaymentObligationRepository obligationRepository;

    public DebtorManagementService(DebtorRepository debtorRepository,
                                   PaymentObligationRepository obligationRepository) {
        this.debtorRepository = debtorRepository;
        this.obligationRepository = obligationRepository;
    }

    @Transactional(readOnly = true)
    public List<DebtorResponse> findAll(String search) {
        List<Debtor> debtors = (search == null || search.isBlank())
                ? debtorRepository.findAll()
                : debtorRepository.findByFullNameContainingIgnoreCaseOrDocumentNumberContainingIgnoreCase(search, search);
        return debtors.stream().map(DebtorResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public DebtorResponse findById(Long id) {
        return DebtorResponse.from(getDebtorEntity(id));
    }

    @Transactional(readOnly = true)
    public DebtorResponse findByChatId(String chatId) {
        Debtor debtor = debtorRepository.findByTelegramChatId(chatId)
                .orElseThrow(() -> new NotFoundException("No existe un cliente vinculado al chatId: " + chatId));
        return DebtorResponse.from(debtor);
    }

    public DebtorResponse create(DebtorRequest request) {
        debtorRepository.findByDocumentNumber(request.documentNumber())
                .ifPresent(existing -> {
                    throw new BusinessException("Ya existe un cliente con el documento " + request.documentNumber());
                });

        Debtor debtor = new Debtor();
        applyRequest(debtor, request);
        return DebtorResponse.from(debtorRepository.save(debtor));
    }

    public DebtorResponse update(Long id, DebtorRequest request) {
        Debtor debtor = getDebtorEntity(id);
        debtorRepository.findByDocumentNumber(request.documentNumber())
                .filter(existing -> !existing.getId().equals(id))
                .ifPresent(existing -> {
                    throw new BusinessException("El documento " + request.documentNumber() + " ya pertenece a otro cliente");
                });

        applyRequest(debtor, request);
        return DebtorResponse.from(debtorRepository.save(debtor));
    }

    public void delete(Long id) {
        Debtor debtor = getDebtorEntity(id);
        obligationRepository.deleteByDebtorId(debtor.getId());
        debtorRepository.delete(debtor);
    }

    public DebtorResponse linkTelegram(LinkTelegramRequest request) {
        Debtor debtor = debtorRepository.findByLinkCodeIgnoreCase(request.linkCode().trim())
                .orElseThrow(() -> new NotFoundException("Código de vinculación inválido: " + request.linkCode()));
        debtor.setTelegramChatId(request.chatId().trim());
        if (request.username() != null && !request.username().isBlank()) {
            debtor.setTelegramUsername(request.username().trim());
        }
        return DebtorResponse.from(debtorRepository.save(debtor));
    }

    public DebtorResponse updateRiskProfile(Long id, UpdateRiskRequest request) {
        Debtor debtor = getDebtorEntity(id);
        if (request.riskProfile() != null) {
            debtor.setRiskProfile(request.riskProfile());
        }
        if (request.preferredContactHour() != null) {
            debtor.setPreferredContactHour(request.preferredContactHour());
        }
        return DebtorResponse.from(debtorRepository.save(debtor));
    }

    public Debtor getDebtorEntity(Long id) {
        return debtorRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Cliente deudor no encontrado con id: " + id));
    }

    private void applyRequest(Debtor debtor, DebtorRequest request) {
        debtor.setFullName(request.fullName().trim());
        debtor.setDocumentNumber(request.documentNumber().trim());
        debtor.setEmail(trimToNull(request.email()));
        debtor.setPhone(trimToNull(request.phone()));
        debtor.setTelegramChatId(trimToNull(request.telegramChatId()));
        debtor.setTelegramUsername(trimToNull(request.telegramUsername()));
        debtor.setRiskProfile(request.riskProfile() != null ? request.riskProfile() : RiskProfile.MODERADO);
        debtor.setPreferredContactHour(request.preferredContactHour() != null ? request.preferredContactHour() : 9);
        debtor.setNotes(trimToNull(request.notes()));
        if (request.active() != null) {
            debtor.setActive(request.active());
        }
    }

    private String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
