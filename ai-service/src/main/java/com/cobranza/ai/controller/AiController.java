package com.cobranza.ai.controller;

import com.cobranza.ai.dto.AiDtos.AiStatusResponse;
import com.cobranza.ai.dto.AiDtos.BehaviorAnalysisRequest;
import com.cobranza.ai.dto.AiDtos.BehaviorAnalysisResponse;
import com.cobranza.ai.dto.AiDtos.GenerateMessageRequest;
import com.cobranza.ai.dto.AiDtos.GenerateMessageResponse;
import com.cobranza.ai.dto.AiDtos.ReplyAnalysisRequest;
import com.cobranza.ai.dto.AiDtos.ReplyAnalysisResponse;
import com.cobranza.ai.model.AiInteractionLog;
import com.cobranza.ai.service.IntelligentCollectionService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/ai")
public class AiController {

    private final IntelligentCollectionService aiService;

    public AiController(IntelligentCollectionService aiService) {
        this.aiService = aiService;
    }

    @GetMapping("/status")
    public AiStatusResponse status() {
        return aiService.getStatus();
    }

    @GetMapping("/logs")
    public List<AiInteractionLog> logs() {
        return aiService.getRecentLogs();
    }

    @PostMapping("/generate-message")
    public GenerateMessageResponse generateMessage(@Valid @RequestBody GenerateMessageRequest request) {
        return aiService.generateReminderMessage(request);
    }

    @PostMapping("/analyze-behavior")
    public BehaviorAnalysisResponse analyzeBehavior(@Valid @RequestBody BehaviorAnalysisRequest request) {
        return aiService.analyzeBehavior(request);
    }

    @PostMapping("/analyze-reply")
    public ReplyAnalysisResponse analyzeReply(@Valid @RequestBody ReplyAnalysisRequest request) {
        return aiService.analyzeCustomerReply(request);
    }
}
