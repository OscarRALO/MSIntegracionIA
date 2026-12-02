package com.cobranza.reminder;

import com.cobranza.reminder.client.ReminderClients;
import com.cobranza.reminder.dto.ReminderDtos.AiMessageResponse;
import com.cobranza.reminder.dto.ReminderDtos.BehaviorAnalysisRequest;
import com.cobranza.reminder.dto.ReminderDtos.BehaviorAnalysisResponse;
import com.cobranza.reminder.dto.ReminderDtos.Frequency;
import com.cobranza.reminder.dto.ReminderDtos.InteractionCounts;
import com.cobranza.reminder.dto.ReminderDtos.ObligationDto;
import com.cobranza.reminder.dto.ReminderDtos.ReminderResponse;
import com.cobranza.reminder.dto.ReminderDtos.TelegramReply;
import com.cobranza.reminder.dto.ReminderDtos.TelegramSendResponse;
import com.cobranza.reminder.dto.ReminderDtos.UpdateReminderRequest;
import com.cobranza.reminder.model.ReminderPhase;
import com.cobranza.reminder.model.ReminderStatus;
import com.cobranza.reminder.repository.PaymentReminderRepository;
import com.cobranza.reminder.repository.ReminderPlanRepository;
import com.cobranza.reminder.service.ReminderEngineService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:automatic_reminders;MODE=PostgreSQL",
        "app.reminder-sync-initial-delay-ms=3600000",
        "app.reminder-dispatch-initial-delay-ms=3600000"
})
class AutomaticReminderTest {

    private static final ZoneId LIMA = ZoneId.of("America/Lima");

    @Autowired
    private ReminderEngineService engine;
    @Autowired
    private PaymentReminderRepository reminders;
    @Autowired
    private ReminderPlanRepository plans;
    @MockitoBean
    private ReminderClients clients;

    @BeforeEach
    void resetPlans() {
        reminders.deleteAll();
        plans.deleteAll();
        when(clients.fetchInteractionCounts(any())).thenReturn(new InteractionCounts(0, 0));
    }

    @Test
    void schedulesDifferentFrequenciesWithoutDuplicatesAndReplacesPendingNoticesAfterExtension() {
        LocalDate due = LocalDate.now(LIMA).plusDays(10);
        ObligationDto punctual = obligation(1, "PUNTUAL", due, "PENDIENTE");
        ObligationDto recurring = obligation(2, "MOROSO", due, "PENDIENTE");
        when(clients.fetchAllObligations()).thenReturn(Optional.of(List.of(punctual, recurring)));
        when(clients.analyzeBehavior(any())).thenAnswer(call -> {
            BehaviorAnalysisRequest request = call.getArgument(0);
            var frequency = request.debtorId() == 1L ? Frequency.BAJA : Frequency.ALTA;
            return Optional.of(new BehaviorAnalysisResponse(request.currentRiskProfile(), 18, frequency, "Historial", "GEMINI"));
        });

        assertThat(engine.syncFromObligations()).containsEntry("createdReminders", 5);
        assertThat(engine.syncFromObligations()).containsEntry("createdReminders", 0);
        assertThat(engine.findReminders(ReminderStatus.PROGRAMADO, 1L, null))
                .extracting(ReminderResponse::scheduledFor).containsExactly(due.minusDays(2).atTime(18, 0));
        List<ReminderResponse> original = engine.findReminders(ReminderStatus.PROGRAMADO, 2L, null);
        assertThat(original).extracting(ReminderResponse::scheduledFor)
                .containsExactly(due.minusDays(3).atTime(18, 0), due.atTime(18, 0),
                        due.plusDays(2).atTime(18, 0), due.plusDays(7).atTime(18, 0));
        assertThat(original.getFirst().strategySummary()).contains("ALTA", "18:00", "GEMINI");

        LocalDate extended = due.plusDays(5);
        when(clients.fetchAllObligations()).thenReturn(Optional.of(List.of(punctual, obligation(2, "MOROSO", extended, "PRORROGA"))));
        assertThat(engine.syncFromObligations()).containsEntry("createdReminders", 3);
        assertThat(engine.findReminders(ReminderStatus.CANCELADO, 2L, null)).hasSize(4);
        assertThat(engine.findReminders(ReminderStatus.PROGRAMADO, 2L, null))
                .extracting(ReminderResponse::scheduledFor)
                .containsExactly(extended.atTime(18, 0), extended.plusDays(2).atTime(18, 0), extended.plusDays(7).atTime(18, 0));

        when(clients.fetchAllObligations()).thenReturn(Optional.of(List.of(punctual, obligation(2, "MOROSO", extended, "PAGADO"))));
        engine.reconcileStatuses();
        assertThat(engine.findReminders(ReminderStatus.PROGRAMADO, 2L, null)).isEmpty();
        assertThat(engine.findReminders(ReminderStatus.PAGADO, 2L, null)).hasSize(3);
    }

    @Test
    void sendsDueReminderOnlyAfterVerifyingObligationAndRecordsTelegramDelivery() {
        ObligationDto obligation = obligation(1, "PUNTUAL", LocalDate.now(LIMA).plusDays(5), "PENDIENTE");
        when(clients.fetchAllObligations()).thenReturn(Optional.of(List.of(obligation)));
        when(clients.analyzeBehavior(any())).thenReturn(Optional.empty());
        engine.syncFromObligations();
        ReminderResponse reminder = engine.findReminders(ReminderStatus.PROGRAMADO, 1L, null).getFirst();
        assertThat(reminder.phase()).isEqualTo(ReminderPhase.PRE_VENCIMIENTO);
        assertThat(reminder.strategySummary()).contains("BAJA", "LOCAL_FALLBACK");
        engine.updateReminder(reminder.id(), new UpdateReminderRequest(LocalDateTime.now(LIMA).minusMinutes(1), null, null));

        when(clients.fetchObligationById(1L)).thenReturn(Optional.empty());
        assertThat(engine.processDueReminders()).isZero();
        verify(clients, never()).sendTelegram(anyString(), anyString());
        assertThat(engine.findById(reminder.id()).status()).isEqualTo(ReminderStatus.PROGRAMADO);

        when(clients.fetchObligationById(1L)).thenReturn(Optional.of(obligation));
        when(clients.generateAiMessage(any(), any())).thenReturn(
                new AiMessageResponse("Hola, tu cuota vence pronto.", "AMIGABLE", 18, "Aviso preventivo", true, "GEMINI"));
        when(clients.sendTelegram("chat-1", "Hola, tu cuota vence pronto."))
                .thenReturn(new TelegramSendResponse(true, 42L, null));

        assertThat(engine.processDueReminders()).isEqualTo(1);
        assertThat(engine.processDueReminders()).isZero();
        assertThat(engine.findById(reminder.id()).status()).isEqualTo(ReminderStatus.ENVIADO);
        verify(clients).sendTelegram("chat-1", "Hola, tu cuota vence pronto.");
        verify(clients).logTracking(any(), eq("chat-1"), eq("SENT"), eq("Hola, tu cuota vence pronto."),
                isNull(), eq(true), eq(42L));
    }

    @Test
    void recentPunctualPaymentsAndTelegramReplyHoursChangeTheNextCalendar() {
        LocalDate today = LocalDate.now(LIMA);
        ObligationDto next = obligation(1, "MOROSO", today.plusDays(7), "PENDIENTE");
        List<ObligationDto> history = List.of(next,
                paidObligation(10, today.minusDays(7)), paidObligation(11, today.minusDays(14)),
                paidObligation(12, today.minusDays(21)));
        when(clients.fetchInteractionCounts(1L)).thenReturn(new InteractionCounts(7, 3));
        when(clients.fetchRecentReplies(1L)).thenReturn(List.of(
                new TelegramReply(replyAt(today.minusDays(7), 20)),
                new TelegramReply(replyAt(today.minusDays(14), 20)),
                new TelegramReply(replyAt(today.minusDays(21), 20))));
        when(clients.fetchAllObligations()).thenReturn(Optional.of(history));
        when(clients.analyzeBehavior(any())).thenReturn(Optional.empty());

        assertThat(engine.syncFromObligations()).containsEntry("createdReminders", 1);
        ReminderResponse reminder = engine.findReminders(ReminderStatus.PROGRAMADO, 1L, null).getFirst();
        assertThat(reminder.scheduledFor()).isEqualTo(today.plusDays(5).atTime(20, 0));
        assertThat(reminder.strategySummary()).contains("Frecuencia BAJA");
        verify(clients).analyzeBehavior(new BehaviorAnalysisRequest(1L, "Cliente 1", "MOROSO",
                4, 3, 1, 0, new BigDecimal("280.00"), 7, 3, 3, 0, 18, 20));
    }

    private ObligationDto paidObligation(long id, LocalDate due) {
        return new ObligationDto(id, 1L, "Cliente 1", "chat-1", "MOROSO", 18,
                "Cuota", new BigDecimal("280.00"), "PEN", due, "PAGADO", replyAt(due, 20));
    }

    private Instant replyAt(LocalDate date, int hour) {
        return date.atTime(hour, 0).atZone(LIMA).toInstant();
    }

    private ObligationDto obligation(long id, String risk, LocalDate due, String status) {
        return new ObligationDto(id, id, "Cliente " + id, "chat-" + id, risk, 18,
                "Cuota", new BigDecimal("280.00"), "PEN", due, status, null);
    }
}
