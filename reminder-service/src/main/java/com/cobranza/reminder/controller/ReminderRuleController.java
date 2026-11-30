package com.cobranza.reminder.controller;

import com.cobranza.reminder.dto.ReminderDtos.ReminderRuleRequest;
import com.cobranza.reminder.dto.ReminderDtos.ReminderRuleResponse;
import com.cobranza.reminder.service.ReminderEngineService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/reminder-rules")
public class ReminderRuleController {

    private final ReminderEngineService engineService;

    public ReminderRuleController(ReminderEngineService engineService) {
        this.engineService = engineService;
    }

    @GetMapping
    public List<ReminderRuleResponse> findAll() {
        return engineService.findAllRules();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ReminderRuleResponse create(@Valid @RequestBody ReminderRuleRequest request) {
        return engineService.createRule(request);
    }

    @PatchMapping("/{id}/toggle")
    public ReminderRuleResponse toggle(@PathVariable Long id) {
        return engineService.toggleRule(id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        engineService.deleteRule(id);
    }
}
