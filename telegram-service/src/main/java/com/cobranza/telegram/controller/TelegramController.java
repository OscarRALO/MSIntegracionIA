package com.cobranza.telegram.controller;

import com.cobranza.telegram.dto.TelegramDtos.BotStatusResponse;
import com.cobranza.telegram.dto.TelegramDtos.SendMessageRequest;
import com.cobranza.telegram.dto.TelegramDtos.SendMessageResponse;
import com.cobranza.telegram.dto.TelegramDtos.SimulateIncomingRequest;
import com.cobranza.telegram.dto.TelegramDtos.SimulateIncomingResponse;
import com.cobranza.telegram.model.TelegramMessageRecord;
import com.cobranza.telegram.service.TelegramBotService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/telegram")
public class TelegramController {

    private final TelegramBotService botService;

    public TelegramController(TelegramBotService botService) {
        this.botService = botService;
    }

    @GetMapping("/status")
    public BotStatusResponse status() {
        return botService.getStatus();
    }

    @GetMapping("/messages")
    public List<TelegramMessageRecord> messages() {
        return botService.getRecentMessages();
    }

    @PostMapping("/send")
    public SendMessageResponse send(@Valid @RequestBody SendMessageRequest request) {
        return botService.sendOutbound(request);
    }

    @PostMapping("/simulate-incoming")
    public SimulateIncomingResponse simulateIncoming(@Valid @RequestBody SimulateIncomingRequest request) {
        return botService.simulateIncoming(request);
    }
}
