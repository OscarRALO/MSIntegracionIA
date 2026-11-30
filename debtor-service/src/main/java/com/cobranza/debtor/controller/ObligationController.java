package com.cobranza.debtor.controller;

import com.cobranza.debtor.dto.ObligationDtos.ExtendRequest;
import com.cobranza.debtor.dto.ObligationDtos.ObligationRequest;
import com.cobranza.debtor.dto.ObligationDtos.ObligationResponse;
import com.cobranza.debtor.model.ObligationStatus;
import com.cobranza.debtor.service.ObligationManagementService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/obligations")
public class ObligationController {

    private final ObligationManagementService obligationService;

    public ObligationController(ObligationManagementService obligationService) {
        this.obligationService = obligationService;
    }

    @GetMapping
    public List<ObligationResponse> findAll(@RequestParam(required = false) ObligationStatus status,
                                            @RequestParam(required = false) Long debtorId) {
        return obligationService.findAll(status, debtorId);
    }

    @GetMapping("/active")
    public List<ObligationResponse> findActive() {
        return obligationService.findActive();
    }

    @GetMapping("/{id}")
    public ObligationResponse findById(@PathVariable Long id) {
        return obligationService.findById(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ObligationResponse create(@Valid @RequestBody ObligationRequest request) {
        return obligationService.create(request);
    }

    @PutMapping("/{id}")
    public ObligationResponse update(@PathVariable Long id, @Valid @RequestBody ObligationRequest request) {
        return obligationService.update(id, request);
    }

    @PostMapping("/{id}/pay")
    public ObligationResponse markAsPaid(@PathVariable Long id) {
        return obligationService.markAsPaid(id);
    }

    @PostMapping("/{id}/extend")
    public ObligationResponse extendDueDate(@PathVariable Long id,
                                            @RequestBody(required = false) ExtendRequest request) {
        return obligationService.extendDueDate(id, request);
    }

    @PostMapping("/refresh-overdue")
    public Map<String, Integer> refreshOverdue() {
        int updated = obligationService.refreshOverdueObligations();
        return Map.of("updatedCount", updated);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        obligationService.delete(id);
    }
}
