package com.cobranza.debtor.controller;

import com.cobranza.debtor.dto.DebtorDtos.DebtorRequest;
import com.cobranza.debtor.dto.DebtorDtos.DebtorResponse;
import com.cobranza.debtor.dto.DebtorDtos.LinkTelegramRequest;
import com.cobranza.debtor.dto.DebtorDtos.UpdateRiskRequest;
import com.cobranza.debtor.dto.ObligationDtos.DebtorBehaviorSummary;
import com.cobranza.debtor.service.DebtorManagementService;
import com.cobranza.debtor.service.ObligationManagementService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/debtors")
public class DebtorController {

    private final DebtorManagementService debtorService;
    private final ObligationManagementService obligationService;

    public DebtorController(DebtorManagementService debtorService,
                            ObligationManagementService obligationService) {
        this.debtorService = debtorService;
        this.obligationService = obligationService;
    }

    @GetMapping
    public List<DebtorResponse> findAll(@RequestParam(required = false) String search) {
        return debtorService.findAll(search);
    }

    @GetMapping("/{id}")
    public DebtorResponse findById(@PathVariable Long id) {
        return debtorService.findById(id);
    }

    @GetMapping("/by-chat/{chatId}")
    public DebtorResponse findByChatId(@PathVariable String chatId) {
        return debtorService.findByChatId(chatId);
    }

    @GetMapping("/{id}/behavior-summary")
    public DebtorBehaviorSummary getBehaviorSummary(@PathVariable Long id) {
        return obligationService.getDebtorSummary(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DebtorResponse create(@Valid @RequestBody DebtorRequest request) {
        return debtorService.create(request);
    }

    @PutMapping("/{id}")
    public DebtorResponse update(@PathVariable Long id, @Valid @RequestBody DebtorRequest request) {
        return debtorService.update(id, request);
    }

    @PostMapping("/link-telegram")
    public DebtorResponse linkTelegram(@Valid @RequestBody LinkTelegramRequest request) {
        return debtorService.linkTelegram(request);
    }

    @PatchMapping("/{id}/risk")
    public DebtorResponse updateRisk(@PathVariable Long id, @Valid @RequestBody UpdateRiskRequest request) {
        return debtorService.updateRiskProfile(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        debtorService.delete(id);
    }
}
