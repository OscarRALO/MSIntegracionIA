package com.cobranza.reminder.controller;

import com.cobranza.reminder.dto.ReminderDtos.CreateReminderRequest;
import com.cobranza.reminder.dto.ReminderDtos.ReminderResponse;
import com.cobranza.reminder.dto.ReminderDtos.UpdateReminderRequest;
import com.cobranza.reminder.model.ReminderStatus;
import com.cobranza.reminder.service.ReminderEngineService;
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
@RequestMapping("/api/reminders")
public class ReminderController {

    private final ReminderEngineService engineService;

    public ReminderController(ReminderEngineService engineService) {
        this.engineService = engineService;
    }

    @GetMapping
    public List<ReminderResponse> findAll(@RequestParam(required = false) ReminderStatus status,
                                          @RequestParam(required = false) Long debtorId,
                                          @RequestParam(required = false) Long obligationId) {
        return engineService.findReminders(status, debtorId, obligationId);
    }

    @GetMapping("/{id}")
    public ReminderResponse findById(@PathVariable Long id) {
        return engineService.findById(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ReminderResponse create(@Valid @RequestBody CreateReminderRequest request) {
        return engineService.createManual(request);
    }

    @PutMapping("/{id}")
    public ReminderResponse update(@PathVariable Long id, @Valid @RequestBody UpdateReminderRequest request) {
        return engineService.updateReminder(id, request);
    }

    @PostMapping("/{id}/generate-ai")
    public ReminderResponse generateAiDraft(@PathVariable Long id) {
        return engineService.generateAiDraft(id);
    }

    @PostMapping("/{id}/send-now")
    public ReminderResponse sendNow(@PathVariable Long id) {
        return engineService.sendNow(id);
    }

    @PostMapping("/{id}/cancel")
    public ReminderResponse cancel(@PathVariable Long id) {
        return engineService.cancelReminder(id);
    }

    @PostMapping("/sync")
    public Map<String, Integer> syncFromObligations() {
        return engineService.syncFromObligations();
    }

    @PostMapping("/process-due")
    public Map<String, Integer> processDue() {
        int processed = engineService.processDueReminders();
        return Map.of("processedCount", processed);
    }

    @PostMapping("/reconcile-status")
    public Map<String, Integer> reconcile() {
        int updated = engineService.reconcileStatuses();
        return Map.of("reconciledCount", updated);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        engineService.deleteReminder(id);
    }
}
