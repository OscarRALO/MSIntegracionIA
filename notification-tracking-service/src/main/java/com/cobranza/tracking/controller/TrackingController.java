package com.cobranza.tracking.controller;

import com.cobranza.tracking.dto.TrackingDtos.CreateTrackingLogRequest;
import com.cobranza.tracking.dto.TrackingDtos.DebtorInteractionCounts;
import com.cobranza.tracking.dto.TrackingDtos.TrackingLogResponse;
import com.cobranza.tracking.dto.TrackingDtos.TrackingSummaryResponse;
import com.cobranza.tracking.model.NotificationDirection;
import com.cobranza.tracking.model.NotificationStatus;
import com.cobranza.tracking.service.TrackingService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/tracking")
public class TrackingController {

    private final TrackingService trackingService;

    public TrackingController(TrackingService trackingService) {
        this.trackingService = trackingService;
    }

    @PostMapping("/logs")
    @ResponseStatus(HttpStatus.CREATED)
    public TrackingLogResponse createLog(@Valid @RequestBody CreateTrackingLogRequest request) {
        return trackingService.record(request);
    }

    @GetMapping("/logs")
    public List<TrackingLogResponse> findLogs(@RequestParam(required = false) Long debtorId,
                                              @RequestParam(required = false) Long obligationId,
                                              @RequestParam(required = false) NotificationDirection direction,
                                              @RequestParam(required = false) NotificationStatus status,
                                              @RequestParam(required = false) Integer limit) {
        return trackingService.findLogs(debtorId, obligationId, direction, status, limit);
    }

    @GetMapping("/summary")
    public TrackingSummaryResponse summary() {
        return trackingService.getSummary();
    }

    @GetMapping("/debtors/{debtorId}/counts")
    public DebtorInteractionCounts debtorCounts(@PathVariable Long debtorId) {
        return trackingService.getDebtorCounts(debtorId);
    }
}
