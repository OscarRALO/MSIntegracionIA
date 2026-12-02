package com.cobranza.reminder.service;

import com.cobranza.reminder.client.ReminderClients;
import com.cobranza.reminder.dto.ReminderDtos.AiMessageResponse;
import com.cobranza.reminder.dto.ReminderDtos.BehaviorAnalysisRequest;
import com.cobranza.reminder.dto.ReminderDtos.BehaviorAnalysisResponse;
import com.cobranza.reminder.dto.ReminderDtos.CreateReminderRequest;
import com.cobranza.reminder.dto.ReminderDtos.Frequency;
import com.cobranza.reminder.dto.ReminderDtos.InteractionCounts;
import com.cobranza.reminder.dto.ReminderDtos.ObligationDto;
import com.cobranza.reminder.dto.ReminderDtos.ReminderResponse;
import com.cobranza.reminder.dto.ReminderDtos.ReminderRuleRequest;
import com.cobranza.reminder.dto.ReminderDtos.ReminderRuleResponse;
import com.cobranza.reminder.dto.ReminderDtos.TelegramSendResponse;
import com.cobranza.reminder.dto.ReminderDtos.UpdateReminderRequest;
import com.cobranza.reminder.model.PaymentReminder;
import com.cobranza.reminder.model.ReminderPhase;
import com.cobranza.reminder.model.ReminderPlan;
import com.cobranza.reminder.model.ReminderRule;
import com.cobranza.reminder.model.ReminderStatus;
import com.cobranza.reminder.repository.PaymentReminderRepository;
import com.cobranza.reminder.repository.ReminderPlanRepository;
import com.cobranza.reminder.repository.ReminderRuleRepository;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@Transactional
public class ReminderEngineService {

    private static final ZoneId COLLECTION_ZONE = ZoneId.of("America/Lima");
    private static final Set<String> ACTIVE_STATUSES = Set.of("PENDIENTE", "VENCIDO", "PRORROGA");
    private static final List<ReminderStatus> OPEN_STATUSES = List.of(
            ReminderStatus.PROGRAMADO, ReminderStatus.ENVIADO, ReminderStatus.ERROR, ReminderStatus.PRORROGA);

    private final PaymentReminderRepository reminderRepository;
    private final ReminderPlanRepository planRepository;
    private final ReminderRuleRepository ruleRepository;
    private final ReminderClients clients;

    public ReminderEngineService(PaymentReminderRepository reminderRepository,
                                 ReminderPlanRepository planRepository,
                                 ReminderRuleRepository ruleRepository,
                                 ReminderClients clients) {
        this.reminderRepository = reminderRepository;
        this.planRepository = planRepository;
        this.ruleRepository = ruleRepository;
        this.clients = clients;
    }

    @Transactional(readOnly = true)
    public List<ReminderResponse> findReminders(ReminderStatus status, Long debtorId, Long obligationId) {
        List<PaymentReminder> list;
        if (debtorId != null) {
            list = reminderRepository.findByDebtorIdOrderByScheduledForAsc(debtorId);
        } else if (obligationId != null) {
            list = reminderRepository.findByObligationIdOrderByScheduledForAsc(obligationId);
        } else {
            list = reminderRepository.findAllByOrderByScheduledForAsc();
        }
        return list.stream()
                .filter(r -> status == null || r.getStatus() == status)
                .map(ReminderResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public ReminderResponse findById(Long id) {
        return ReminderResponse.from(reminderRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Recordatorio no encontrado: " + id)));
    }

    public ReminderResponse createManual(CreateReminderRequest req) {
        ObligationDto ob = clients.fetchObligationById(req.obligationId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Obligación no encontrada: " + req.obligationId()));

        PaymentReminder reminder = buildFromObligation(
                ob,
                req.phase() != null ? req.phase() : ReminderPhase.PERSONALIZADO,
                req.scheduledFor()
        );
        reminder.setAutomatic(false);
        if (req.customMessage() != null && !req.customMessage().isBlank()) {
            reminder.setGeneratedMessage(req.customMessage().trim());
        }
        return ReminderResponse.from(reminderRepository.save(reminder));
    }

    public ReminderResponse updateReminder(Long id, UpdateReminderRequest req) {
        PaymentReminder reminder = getReminderEntity(id);
        reminder.setScheduledFor(req.scheduledFor());
        if (req.status() != null) {
            reminder.setStatus(req.status());
        }
        if (req.generatedMessage() != null) {
            reminder.setGeneratedMessage(req.generatedMessage().isBlank() ? null : req.generatedMessage().trim());
        }
        return ReminderResponse.from(reminderRepository.save(reminder));
    }

    public ReminderResponse cancelReminder(Long id) {
        PaymentReminder reminder = getReminderEntity(id);
        reminder.setStatus(ReminderStatus.CANCELADO);
        return ReminderResponse.from(reminderRepository.save(reminder));
    }

    public void deleteReminder(Long id) {
        PaymentReminder reminder = getReminderEntity(id);
        reminderRepository.delete(reminder);
    }

    public ReminderResponse generateAiDraft(Long id) {
        PaymentReminder reminder = getReminderEntity(id);
        ObligationDto ob = clients.fetchObligationById(reminder.getObligationId()).orElse(null);
        if (ob != null && reminder.getDebtorId().equals(ob.debtorId())
                && (!reminder.isAutomatic() || matchesObligation(reminder, ob))) {
            syncSnapshot(reminder, ob);
        }
        AiMessageResponse ai = clients.generateAiMessage(reminder, ob);
        reminder.setGeneratedMessage(ai.message());
        reminder.setAiRecommendation(ai.recommendedTone() + " (" + ai.recommendedContactHour() + "h) - " + ai.strategyNote());
        return ReminderResponse.from(reminderRepository.save(reminder));
    }

    public ReminderResponse sendNow(Long id) {
        PaymentReminder reminder = getReminderEntity(id);
        if (reminder.getStatus() == ReminderStatus.CANCELADO || reminder.getStatus() == ReminderStatus.PAGADO
                || reminder.isAutomatic() && reminder.getStatus() == ReminderStatus.ENVIADO) {
            return ReminderResponse.from(reminder);
        }
        return ReminderResponse.from(dispatchReminder(reminder));
    }

    @Scheduled(fixedDelayString = "${app.reminder-sync-delay-ms:60000}",
            initialDelayString = "${app.reminder-sync-initial-delay-ms:15000}")
    public Map<String, Integer> syncFromObligations() {
        Optional<List<ObligationDto>> fetched = clients.fetchAllObligations();
        if (fetched.isEmpty()) {
            return Map.of("createdReminders", 0, "reconciledCount", 0);
        }

        List<ObligationDto> obligations = fetched.get();
        Map<Long, ObligationDto> byId = obligations.stream()
                .collect(Collectors.toMap(ObligationDto::id, o -> o));
        Map<Long, List<ObligationDto>> byDebtor = obligations.stream()
                .collect(Collectors.groupingBy(ObligationDto::debtorId));
        Map<Long, List<PaymentReminder>> remindersByObligation = reminderRepository.findByStatusIn(OPEN_STATUSES)
                .stream().collect(Collectors.groupingBy(PaymentReminder::getObligationId));
        Map<Long, ReminderPlan> plans = planRepository.findAll().stream()
                .collect(Collectors.toMap(ReminderPlan::getObligationId, p -> p));
        List<ReminderRule> rules = ruleRepository.findByEnabledTrueOrderByDaysOffsetAsc();
        String ruleContext = rules.stream()
                .map(rule -> "%s:%s:%s:%s".formatted(rule.getId(), rule.getPhase(), rule.getDaysOffset(), rule.getDefaultHour()))
                .sorted().collect(Collectors.joining(","));
        Map<Long, BehaviorAnalysisResponse> strategies = new HashMap<>();
        int reconciled = reconcileStatuses(byId, remindersByObligation, plans, ruleContext);

        int created = 0;
        LocalDate today = LocalDate.now(COLLECTION_ZONE);
        for (ObligationDto ob : obligations) {
            ReminderPlan plan = plans.get(ob.id());
            String context = planningContext(ob, ruleContext);
            if (!ACTIVE_STATUSES.contains(ob.status()) || (plan != null && plan.matches(ob.debtorId(), ob.dueDate(), context))) {
                continue;
            }
            BehaviorAnalysisResponse strategy = strategies.computeIfAbsent(ob.debtorId(),
                    id -> analyzeStrategy(ob, byDebtor.get(id), today));
            List<PaymentReminder> existing = remindersByObligation.getOrDefault(ob.id(), List.of());
            created += schedulePlan(ob, strategy, rules, existing, today);
            if (plan == null) {
                planRepository.save(new ReminderPlan(ob.id(), ob.debtorId(), ob.dueDate(), context));
            } else {
                plan.revise(ob.debtorId(), ob.dueDate(), context);
            }
        }
        return Map.of("createdReminders", created, "reconciledCount", reconciled);
    }

    private String planningContext(ObligationDto obligation, String ruleContext) {
        return "%s:%s:%s:%s".formatted(obligation.debtorRiskProfile(), obligation.debtorPreferredHour(),
                "PRORROGA".equals(obligation.status()), ruleContext);
    }

    private BehaviorAnalysisResponse analyzeStrategy(ObligationDto ob, List<ObligationDto> history, LocalDate today) {
        InteractionCounts counts = clients.fetchInteractionCounts(ob.debtorId());
        List<ObligationDto> paid = history.stream().filter(item -> "PAGADO".equals(item.status())).toList();
        List<ObligationDto> recentPayments = paid.stream()
                .filter(item -> item.paidAt() != null)
                .sorted(Comparator.comparing(ObligationDto::paidAt).reversed())
                .limit(3)
                .toList();
        long late = recentPayments.stream()
                .filter(item -> item.paidAt().atZone(COLLECTION_ZONE).toLocalDate().isAfter(item.dueDate()))
                .count();
        long overdue = history.stream()
                .filter(item -> "INCUMPLIDO".equals(item.status())
                        || ACTIVE_STATUSES.contains(item.status()) && item.dueDate().isBefore(today))
                .count();
        BigDecimal pendingAmount = history.stream().filter(item -> ACTIVE_STATUSES.contains(item.status()))
                .map(ObligationDto::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        Integer replyHour = counts.inboundCount() >= 3 ? findCommonReplyHour(ob.debtorId()) : null;
        BehaviorAnalysisRequest request = new BehaviorAnalysisRequest(ob.debtorId(), ob.debtorName(), ob.debtorRiskProfile(),
                history.size(), paid.size(), history.size() - paid.size() - overdue, overdue, pendingAmount,
                counts.outboundCount(), counts.inboundCount(), recentPayments.size(), late, ob.debtorPreferredHour(), replyHour);
        return clients.analyzeBehavior(request)
                .filter(result -> result.recommendedFrequency() != null
                        && Set.of("PUNTUAL", "MODERADO", "MOROSO").contains(
                                Objects.toString(result.recommendedRiskProfile(), "")))
                .orElseGet(() -> fallbackStrategy(request));
    }

    private Integer findCommonReplyHour(Long debtorId) {
        Map<Integer, Long> byHour = clients.fetchRecentReplies(debtorId).stream()
                .filter(reply -> reply.createdAt() != null)
                .map(reply -> reply.createdAt().atZone(COLLECTION_ZONE).getHour())
                .filter(hour -> hour >= 7 && hour <= 21)
                .collect(Collectors.groupingBy(hour -> hour, Collectors.counting()));
        return byHour.entrySet().stream()
                .filter(entry -> entry.getValue() >= 3)
                .max(Map.Entry.<Integer, Long>comparingByValue().thenComparing(Map.Entry::getKey))
                .map(Map.Entry::getKey)
                .orElse(null);
    }

    private BehaviorAnalysisResponse fallbackStrategy(BehaviorAnalysisRequest request) {
        Frequency frequency = Frequency.MEDIA;
        if (request.recentLateCount() >= 2 || request.overdueCount() >= 2
                || (request.recentPaidCount() < 3 && "MOROSO".equals(request.currentRiskProfile()))) {
            frequency = Frequency.ALTA;
        } else if (request.overdueCount() == 0 && request.recentLateCount() == 0
                && (request.recentPaidCount() >= 3 || "PUNTUAL".equals(request.currentRiskProfile()))) {
            frequency = Frequency.BAJA;
        }
        String profile = switch (frequency) {
            case BAJA -> "PUNTUAL";
            case MEDIA -> "MODERADO";
            case ALTA -> "MOROSO";
        };
        Integer hour = request.commonReplyHour() != null ? request.commonReplyHour() : request.preferredContactHour();
        return new BehaviorAnalysisResponse(profile, hour, frequency,
                "Estrategia calculada con el perfil y el historial reciente de pagos.", "LOCAL_FALLBACK");
    }

    private int schedulePlan(ObligationDto ob, BehaviorAnalysisResponse strategy, List<ReminderRule> rules,
                             List<PaymentReminder> existing, LocalDate today) {
        Set<ReminderPhase> phases = switch (strategy.recommendedFrequency()) {
            case BAJA -> EnumSet.of(ReminderPhase.PRE_VENCIMIENTO);
            case MEDIA -> EnumSet.of(ReminderPhase.PRE_VENCIMIENTO, ReminderPhase.DIA_VENCIMIENTO, ReminderPhase.MORA_TEMPRANA);
            case ALTA -> EnumSet.complementOf(EnumSet.of(ReminderPhase.PERSONALIZADO));
        };
        if ("PRORROGA".equals(ob.status())) {
            phases.remove(ReminderPhase.PRE_VENCIMIENTO);
            phases.add(ReminderPhase.DIA_VENCIMIENTO);
        }
        for (PaymentReminder reminder : existing) {
            if (matchesObligation(reminder, ob)
                    && (reminder.getStatus() == ReminderStatus.ENVIADO
                        || reminder.getStatus() == ReminderStatus.PRORROGA && reminder.getLastSentAt() != null)) {
                phases.remove(reminder.getPhase());
            }
        }
        int created = 0;
        for (ReminderRule rule : rules) {
            if (!phases.remove(rule.getPhase())) {
                continue;
            }
            int offset = strategy.recommendedFrequency() == Frequency.BAJA
                    && rule.getPhase() == ReminderPhase.PRE_VENCIMIENTO ? -2 : rule.getDaysOffset();
            LocalDate date = ob.dueDate().plusDays(offset);
            if (date.isBefore(today)) {
                boolean preventiveStillUseful = rule.getPhase() == ReminderPhase.PRE_VENCIMIENTO
                        && (ob.dueDate().isAfter(today)
                            || (ob.dueDate().equals(today) && strategy.recommendedFrequency() == Frequency.BAJA));
                if (!preventiveStillUseful) {
                    continue;
                }
                date = today;
            }
            int hour = strategy.optimalContactHour() != null ? strategy.optimalContactHour() : rule.getDefaultHour();
            hour = Math.clamp(hour, 7, 21);
            PaymentReminder reminder = buildFromObligation(ob, rule.getPhase(), date.atTime(LocalTime.of(hour, 0)));
            reminder.setAutomatic(true);
            reminder.setStrategyRiskProfile(strategy.recommendedRiskProfile());
            reminder.setStrategySummary("Frecuencia %s · Perfil %s · %02d:00 Lima · %s. %s".formatted(
                    strategy.recommendedFrequency(), strategy.recommendedRiskProfile(), hour,
                    strategy.provider(), strategy.summary()));
            reminderRepository.save(reminder);
            created++;
        }
        return created;
    }

    @Scheduled(fixedDelayString = "${app.reminder-dispatch-delay-ms:60000}",
            initialDelayString = "${app.reminder-dispatch-initial-delay-ms:30000}")
    public int processDueReminders() {
        List<PaymentReminder> dueList = reminderRepository.findByStatusAndScheduledForLessThanEqual(
                ReminderStatus.PROGRAMADO, LocalDateTime.now(COLLECTION_ZONE));
        int processed = 0;
        for (PaymentReminder reminder : dueList) {
            dispatchReminder(reminder);
            if (reminder.getStatus() != ReminderStatus.PROGRAMADO) {
                processed++;
            }
        }
        return processed;
    }

    public int reconcileStatuses() {
        return syncFromObligations().get("reconciledCount");
    }

    private int reconcileStatuses(Map<Long, ObligationDto> obligations,
                                  Map<Long, List<PaymentReminder>> remindersByObligation,
                                  Map<Long, ReminderPlan> plans, String ruleContext) {
        int updated = 0;
        for (var entry : remindersByObligation.entrySet()) {
            ObligationDto ob = obligations.get(entry.getKey());
            ReminderPlan plan = plans.get(entry.getKey());
            boolean currentPlan = ob != null && plan != null
                    && plan.matches(ob.debtorId(), ob.dueDate(), planningContext(ob, ruleContext));
            for (PaymentReminder reminder : entry.getValue()) {
                boolean alreadySent = reminder.getStatus() == ReminderStatus.ENVIADO
                        || reminder.getStatus() == ReminderStatus.PRORROGA && reminder.getLastSentAt() != null;
                ReminderStatus next = null;
                if (ob != null && "PAGADO".equals(ob.status()) && reminder.getDebtorId().equals(ob.debtorId())) {
                    next = ReminderStatus.PAGADO;
                } else if (ob != null && "INCUMPLIDO".equals(ob.status()) && reminder.getDebtorId().equals(ob.debtorId())) {
                    next = ReminderStatus.INCUMPLIDO;
                } else if (!alreadySent && (ob == null || !reminder.getDebtorId().equals(ob.debtorId())
                        || reminder.isAutomatic() && (!currentPlan || !matchesObligation(reminder, ob)))) {
                    next = ReminderStatus.CANCELADO;
                }
                if (next != null && next != reminder.getStatus()) {
                    reminder.setStatus(next);
                    updated++;
                }
            }
        }
        for (Long id : plans.keySet()) {
            ObligationDto obligation = obligations.get(id);
            if (obligation == null || !ACTIVE_STATUSES.contains(obligation.status())) {
                planRepository.deleteById(id);
            }
        }
        return updated;
    }

    // --- Rules CRUD ---

    @Transactional(readOnly = true)
    public List<ReminderRuleResponse> findAllRules() {
        return ruleRepository.findAllByOrderByDaysOffsetAsc().stream()
                .map(ReminderRuleResponse::from)
                .toList();
    }

    public ReminderRuleResponse createRule(ReminderRuleRequest req) {
        ReminderRule rule = new ReminderRule();
        rule.setName(req.name().trim());
        rule.setPhase(req.phase());
        rule.setDaysOffset(req.daysOffset());
        rule.setDefaultHour(req.defaultHour() != null ? req.defaultHour() : 9);
        rule.setEnabled(req.enabled() == null || req.enabled());
        rule.setDescription(req.description());
        return ReminderRuleResponse.from(ruleRepository.save(rule));
    }

    public ReminderRuleResponse toggleRule(Long ruleId) {
        ReminderRule rule = ruleRepository.findById(ruleId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Regla no encontrada: " + ruleId));
        rule.setEnabled(!rule.isEnabled());
        return ReminderRuleResponse.from(ruleRepository.save(rule));
    }

    public void deleteRule(Long ruleId) {
        ruleRepository.deleteById(ruleId);
    }

    // --- Internal helpers ---

    private PaymentReminder dispatchReminder(PaymentReminder reminder) {
        ObligationDto obligation = clients.fetchObligationById(reminder.getObligationId()).orElse(null);
        if (obligation == null) {
            reminder.setLastError("No se pudo verificar la obligación. Se pospone el envío.");
            return reminder;
        }
        if (!reminder.getDebtorId().equals(obligation.debtorId())
                || (reminder.isAutomatic() && !matchesObligation(reminder, obligation))) {
            reminder.setStatus(ReminderStatus.CANCELADO);
            return reminder;
        }
        if ("PAGADO".equals(obligation.status()) || "INCUMPLIDO".equals(obligation.status())) {
            reminder.setStatus(ReminderStatus.valueOf(obligation.status()));
            return reminder;
        }
        syncSnapshot(reminder, obligation);
        String chatId = reminder.getTelegramChatId();
        if (reminder.isAutomatic() && (chatId == null || chatId.isBlank())) {
            reminder.setLastError("El cliente aún no ha vinculado su Telegram (/vincular).");
            return reminder;
        }

        boolean aiGenerated = false;
        if (reminder.getGeneratedMessage() == null || reminder.getGeneratedMessage().isBlank()) {
            AiMessageResponse ai = clients.generateAiMessage(reminder, obligation);
            reminder.setGeneratedMessage(ai.message());
            reminder.setAiRecommendation(ai.recommendedTone() + " (" + ai.recommendedContactHour() + "h) - " + ai.strategyNote());
            aiGenerated = ai.usedGemini();
        }

        reminder.setAttempts(reminder.getAttempts() + 1);
        reminder.setLastSentAt(Instant.now());

        if (chatId == null || chatId.isBlank()) {
            String err = "El cliente aún no ha vinculado su Telegram (/vincular)";
            reminder.setStatus(ReminderStatus.ERROR);
            reminder.setLastError(err);
            PaymentReminder saved = reminderRepository.save(reminder);
            clients.logTracking(saved, null, "FAILED", saved.getGeneratedMessage(), err, aiGenerated, null);
            return saved;
        }

        TelegramSendResponse sendResult = clients.sendTelegram(chatId, reminder.getGeneratedMessage());
        if (sendResult.success()) {
            reminder.setStatus(ReminderStatus.ENVIADO);
            reminder.setLastError(null);
            PaymentReminder saved = reminderRepository.save(reminder);
            clients.logTracking(saved, chatId, "SENT", saved.getGeneratedMessage(), null, aiGenerated, sendResult.telegramMessageId());
            return saved;
        } else {
            reminder.setStatus(ReminderStatus.ERROR);
            String error = sendResult.errorMessage();
            reminder.setLastError(error == null || error.length() <= 500 ? error : error.substring(0, 500));
            PaymentReminder saved = reminderRepository.save(reminder);
            clients.logTracking(saved, chatId, "FAILED", saved.getGeneratedMessage(), sendResult.errorMessage(), aiGenerated, null);
            return saved;
        }
    }

    private PaymentReminder buildFromObligation(ObligationDto ob, ReminderPhase phase, LocalDateTime scheduledFor) {
        PaymentReminder reminder = new PaymentReminder();
        reminder.setDebtorId(ob.debtorId());
        reminder.setDebtorName(ob.debtorName());
        reminder.setTelegramChatId(ob.debtorTelegramChatId());
        reminder.setObligationId(ob.id());
        reminder.setConcept(ob.concept());
        reminder.setAmount(ob.amount());
        reminder.setCurrency(ob.currency());
        reminder.setDueDate(ob.dueDate());
        reminder.setPhase(phase);
        reminder.setScheduledFor(scheduledFor);
        reminder.setStatus(ReminderStatus.PROGRAMADO);
        return reminder;
    }

    private boolean matchesObligation(PaymentReminder reminder, ObligationDto obligation) {
        return reminder.getDebtorId().equals(obligation.debtorId()) && reminder.getDueDate().equals(obligation.dueDate());
    }

    private void syncSnapshot(PaymentReminder reminder, ObligationDto obligation) {
        reminder.setTelegramChatId(obligation.debtorTelegramChatId());
        reminder.setDebtorName(obligation.debtorName());
        reminder.setConcept(obligation.concept());
        reminder.setAmount(obligation.amount());
        reminder.setCurrency(obligation.currency());
        reminder.setDueDate(obligation.dueDate());
    }

    private PaymentReminder getReminderEntity(Long id) {
        return reminderRepository.findForUpdate(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Recordatorio no encontrado: " + id));
    }
}
