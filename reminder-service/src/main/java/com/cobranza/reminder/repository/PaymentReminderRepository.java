package com.cobranza.reminder.repository;

import com.cobranza.reminder.model.PaymentReminder;
import com.cobranza.reminder.model.ReminderStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PaymentReminderRepository extends JpaRepository<PaymentReminder, Long> {

    List<PaymentReminder> findAllByOrderByScheduledForAsc();

    List<PaymentReminder> findByDebtorIdOrderByScheduledForAsc(Long debtorId);

    List<PaymentReminder> findByObligationIdOrderByScheduledForAsc(Long obligationId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<PaymentReminder> findByStatusAndScheduledForLessThanEqual(ReminderStatus status, LocalDateTime cutoff);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<PaymentReminder> findByStatusIn(Collection<ReminderStatus> statuses);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from PaymentReminder r where r.id = :id")
    Optional<PaymentReminder> findForUpdate(@Param("id") Long id);
}
