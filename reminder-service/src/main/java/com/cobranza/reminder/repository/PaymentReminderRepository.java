package com.cobranza.reminder.repository;

import com.cobranza.reminder.model.PaymentReminder;
import com.cobranza.reminder.model.ReminderPhase;
import com.cobranza.reminder.model.ReminderStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public interface PaymentReminderRepository extends JpaRepository<PaymentReminder, Long> {

    List<PaymentReminder> findAllByOrderByScheduledForAsc();

    List<PaymentReminder> findByDebtorIdOrderByScheduledForAsc(Long debtorId);

    List<PaymentReminder> findByObligationIdOrderByScheduledForAsc(Long obligationId);

    List<PaymentReminder> findByStatusAndScheduledForLessThanEqual(ReminderStatus status, LocalDateTime cutoff);

    List<PaymentReminder> findByStatusIn(Collection<ReminderStatus> statuses);

    boolean existsByObligationIdAndPhase(Long obligationId, ReminderPhase phase);
}
