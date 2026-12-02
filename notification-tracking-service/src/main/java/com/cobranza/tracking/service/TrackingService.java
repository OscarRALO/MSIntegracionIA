package com.cobranza.tracking.service;

import com.cobranza.tracking.dto.TrackingDtos.CreateTrackingLogRequest;
import com.cobranza.tracking.dto.TrackingDtos.DebtorInteractionCounts;
import com.cobranza.tracking.dto.TrackingDtos.TrackingLogResponse;
import com.cobranza.tracking.dto.TrackingDtos.TrackingSummaryResponse;
import com.cobranza.tracking.model.NotificationDirection;
import com.cobranza.tracking.model.NotificationLog;
import com.cobranza.tracking.model.NotificationStatus;
import com.cobranza.tracking.repository.NotificationLogRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Transactional
public class TrackingService {

    private final NotificationLogRepository repository;

    public TrackingService(NotificationLogRepository repository) {
        this.repository = repository;
    }

    public TrackingLogResponse record(CreateTrackingLogRequest req) {
        NotificationLog log = new NotificationLog();
        log.setReminderId(req.reminderId());
        log.setDebtorId(req.debtorId());
        log.setDebtorName(req.debtorName());
        log.setObligationId(req.obligationId());
        log.setTelegramChatId(req.telegramChatId());
        log.setChannel(req.channel() != null && !req.channel().isBlank() ? req.channel() : "TELEGRAM");
        log.setDirection(req.direction());
        log.setStatus(req.status());
        log.setMessageContent(req.messageContent());
        log.setErrorMessage(req.errorMessage());
        log.setAiGenerated(req.aiGenerated());
        log.setDetectedIntent(req.detectedIntent());
        log.setTelegramMessageId(req.telegramMessageId());
        return TrackingLogResponse.from(repository.save(log));
    }

    @Transactional(readOnly = true)
    public List<TrackingLogResponse> findLogs(Long debtorId,
                                              Long obligationId,
                                              NotificationDirection direction,
                                              NotificationStatus status,
                                              Integer limit) {
        List<NotificationLog> base;
        if (debtorId != null) {
            base = repository.findByDebtorIdOrderByCreatedAtDesc(debtorId);
        } else if (obligationId != null) {
            base = repository.findByObligationIdOrderByCreatedAtDesc(obligationId);
        } else {
            base = repository.findAllByOrderByCreatedAtDesc();
        }
        return base.stream()
                .filter(l -> direction == null || l.getDirection() == direction)
                .filter(l -> status == null || l.getStatus() == status)
                .limit(limit == null ? Long.MAX_VALUE : Math.max(0, limit))
                .map(TrackingLogResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public TrackingSummaryResponse getSummary() {
        long total = repository.count();
        long sent = repository.countByDirectionAndStatus(NotificationDirection.OUTBOUND, NotificationStatus.SENT);
        long failed = repository.countByDirectionAndStatus(NotificationDirection.OUTBOUND, NotificationStatus.FAILED);
        long inbound = repository.countByDirection(NotificationDirection.INBOUND);
        long aiCount = repository.countByAiGeneratedTrue();

        Map<String, Long> intents = repository.findAllByOrderByCreatedAtDesc().stream()
                .filter(l -> l.getDetectedIntent() != null && !l.getDetectedIntent().isBlank())
                .collect(Collectors.groupingBy(NotificationLog::getDetectedIntent, Collectors.counting()));

        return new TrackingSummaryResponse(total, sent, failed, inbound, aiCount, intents);
    }

    @Transactional(readOnly = true)
    public DebtorInteractionCounts getDebtorCounts(Long debtorId) {
        long outbound = repository.countByDebtorIdAndDirection(debtorId, NotificationDirection.OUTBOUND);
        long inbound = repository.countByDebtorIdAndDirection(debtorId, NotificationDirection.INBOUND);
        return new DebtorInteractionCounts(debtorId, outbound, inbound);
    }
}
