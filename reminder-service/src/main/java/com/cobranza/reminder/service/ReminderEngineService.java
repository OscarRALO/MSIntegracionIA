package com.cobranza.reminder.service;

import com.cobranza.reminder.client.ReminderClients;
import com.cobranza.reminder.dto.ReminderDtos.AiMessageResponse;
import com.cobranza.reminder.dto.ReminderDtos.CreateReminderRequest;
import com.cobranza.reminder.dto.ReminderDtos.ObligationDto;
import com.cobranza.reminder.dto.ReminderDtos.ReminderResponse;
import com.cobranza.reminder.dto.ReminderDtos.ReminderRuleRequest;
import com.cobranza.reminder.dto.ReminderDtos.ReminderRuleResponse;
import com.cobranza.reminder.dto.ReminderDtos.TelegramSendResponse;
import com.cobranza.reminder.dto.ReminderDtos.UpdateReminderRequest;
import com.cobranza.reminder.model.PaymentReminder;
import com.cobranza.reminder.model.ReminderPhase;
import com.cobranza.reminder.model.ReminderRule;
import com.cobranza.reminder.model.ReminderStatus;
import com.cobranza.reminder.repository.PaymentReminderRepository;
import com.cobranza.reminder.repository.ReminderRuleRepository;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@Transactional
public class ReminderEngineService {

    private final PaymentReminderRepository reminderRepository;
    private final ReminderRuleRepository ruleRepository;
    private final ReminderClients clients;

    public ReminderEngineService(PaymentReminderRepository reminderRepository,
                                 ReminderRuleRepository ruleRepository,
                                 ReminderClients clients) {
        this.reminderRepository = reminderRepository;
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
        return ReminderResponse.from(getReminderEntity(id));
    }

    public ReminderResponse createManual(CreateReminderRequest req) {
        ObligationDto ob = clients.fetchObligationById(req.obligationId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Obligación no encontrada: " + req.obligationId()));

        PaymentReminder reminder = buildFromObligation(
                ob,
                req.phase() != null ? req.phase() : ReminderPhase.PERSONALIZADO,
                req.scheduledFor()
        );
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
        if (ob != null) {
            syncSnapshot(reminder, ob);
        }
        AiMessageResponse ai = clients.generateAiMessage(reminder, ob);
        reminder.setGeneratedMessage(ai.message());
        reminder.setAiRecommendation(ai.recommendedTone() + " (" + ai.recommendedContactHour() + "h) - " + ai.strategyNote());
        return ReminderResponse.from(reminderRepository.save(reminder));
    }

    public ReminderResponse sendNow(Long id) {
        PaymentReminder reminder = getReminderEntity(id);
        return ReminderResponse.from(dispatchReminder(reminder));
    }

    public Map<String, Integer> syncFromObligations() {
        List<ObligationDto> activeObligations = clients.fetchActiveObligations();
        List<ReminderRule> rules = ruleRepository.findByEnabledTrueOrderByDaysOffsetAsc();
        int created = 0;

        LocalDateTime now = LocalDateTime.now();
        for (ObligationDto ob : activeObligations) {
            for (ReminderRule rule : rules) {
                if (reminderRepository.existsByObligationIdAndPhase(ob.id(), rule.getPhase())) {
                    continue;
                }
                int targetHour = ob.debtorPreferredHour() != null ? ob.debtorPreferredHour() : rule.getDefaultHour();
                targetHour = Math.max(7, Math.min(21, targetHour));

                LocalDate targetDate = ob.dueDate().plusDays(rule.getDaysOffset());
                LocalDateTime scheduledFor = LocalDateTime.of(targetDate, LocalTime.of(targetHour, 0));

                if (rule.getDaysOffset() < 0 && targetDate.isBefore(LocalDate.now())) {
                    // Si la regla preventiva ya quedó atrás pero la obligación sigue activa y vence pronto,
                    // no creamos un aviso preventivo vencido salvo que falte poco para la fecha de vencimiento.
                    if (ob.dueDate().isBefore(LocalDate.now())) {
                        continue;
                    }
                    scheduledFor = now.plusMinutes(5);
                } else if (scheduledFor.isBefore(now)) {
                    scheduledFor = now;
                }

                PaymentReminder reminder = buildFromObligation(ob, rule.getPhase(), scheduledFor);
                reminderRepository.save(reminder);
                created++;
            }
        }
        int reconciled = reconcileStatuses();
        return Map.of("createdReminders", created, "reconciledCount", reconciled);
    }

    @Scheduled(fixedDelay = 60_000)
    public int processDueReminders() {
        List<PaymentReminder> dueList = reminderRepository.findByStatusAndScheduledForLessThanEqual(
                ReminderStatus.PROGRAMADO, LocalDateTime.now());
        int processed = 0;
        for (PaymentReminder reminder : dueList) {
            dispatchReminder(reminder);
            processed++;
        }
        return processed;
    }

    public int reconcileStatuses() {
        List<ObligationDto> allObligations = clients.fetchAllObligations();
        if (allObligations.isEmpty()) {
            return 0;
        }
        Map<Long, ObligationDto> obMap = allObligations.stream()
                .collect(Collectors.toMap(ObligationDto::id, o -> o, (a, b) -> a));

        List<PaymentReminder> openReminders = reminderRepository.findByStatusIn(
                List.of(ReminderStatus.PROGRAMADO, ReminderStatus.ENVIADO, ReminderStatus.ERROR, ReminderStatus.PRORROGA));

        int updated = 0;
        for (PaymentReminder r : openReminders) {
            ObligationDto ob = obMap.get(r.getObligationId());
            if (ob == null) {
                continue;
            }
            boolean changed = syncSnapshot(r, ob);
            if ("PAGADO".equalsIgnoreCase(ob.status()) && r.getStatus() != ReminderStatus.PAGADO) {
                r.setStatus(ReminderStatus.PAGADO);
                changed = true;
            } else if ("PRORROGA".equalsIgnoreCase(ob.status()) && r.getStatus() == ReminderStatus.ENVIADO) {
                r.setStatus(ReminderStatus.PRORROGA);
                changed = true;
            } else if ("INCUMPLIDO".equalsIgnoreCase(ob.status()) && r.getStatus() != ReminderStatus.INCUMPLIDO) {
                r.setStatus(ReminderStatus.INCUMPLIDO);
                changed = true;
            }
            if (changed) {
                reminderRepository.save(r);
                updated++;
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
        Optional<ObligationDto> obOpt = clients.fetchObligationById(reminder.getObligationId());
        if (obOpt.isPresent()) {
            ObligationDto ob = obOpt.get();
            syncSnapshot(reminder, ob);
            if ("PAGADO".equalsIgnoreCase(ob.status())) {
                reminder.setStatus(ReminderStatus.PAGADO);
                return reminderRepository.save(reminder);
            }
        }

        boolean aiGenerated = false;
        if (reminder.getGeneratedMessage() == null || reminder.getGeneratedMessage().isBlank()) {
            AiMessageResponse ai = clients.generateAiMessage(reminder, obOpt.orElse(null));
            reminder.setGeneratedMessage(ai.message());
            reminder.setAiRecommendation(ai.recommendedTone() + " (" + ai.recommendedContactHour() + "h) - " + ai.strategyNote());
            aiGenerated = ai.usedGemini();
        }

        reminder.setAttempts(reminder.getAttempts() + 1);
        reminder.setLastSentAt(Instant.now());

        String chatId = reminder.getTelegramChatId();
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
            reminder.setLastError(sendResult.errorMessage());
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

    private boolean syncSnapshot(PaymentReminder r, ObligationDto ob) {
        boolean changed = false;
        if (ob.debtorTelegramChatId() != null && !ob.debtorTelegramChatId().equals(r.getTelegramChatId())) {
            r.setTelegramChatId(ob.debtorTelegramChatId());
            changed = true;
        }
        if (ob.dueDate() != null && !ob.dueDate().equals(r.getDueDate())) {
            r.setDueDate(ob.dueDate());
            changed = true;
        }
        return changed;
    }

    private PaymentReminder getReminderEntity(Long id) {
        return reminderRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Recordatorio no encontrado: " + id));
    }
}
