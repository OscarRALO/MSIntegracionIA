package com.cobranza.debtor.repository;

import com.cobranza.debtor.model.ObligationStatus;
import com.cobranza.debtor.model.PaymentObligation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface PaymentObligationRepository extends JpaRepository<PaymentObligation, Long> {

    @Query("SELECT o FROM PaymentObligation o JOIN FETCH o.debtor ORDER BY o.dueDate ASC, o.id DESC")
    List<PaymentObligation> findAllWithDebtor();

    @Query("SELECT o FROM PaymentObligation o JOIN FETCH o.debtor WHERE o.debtor.id = :debtorId ORDER BY o.dueDate ASC")
    List<PaymentObligation> findByDebtorIdWithDebtor(Long debtorId);

    @Query("SELECT o FROM PaymentObligation o JOIN FETCH o.debtor WHERE o.status IN :statuses ORDER BY o.dueDate ASC")
    List<PaymentObligation> findByStatusInWithDebtor(Collection<ObligationStatus> statuses);

    List<PaymentObligation> findByStatusAndDueDateBefore(ObligationStatus status, LocalDate date);

    long countByDebtorIdAndStatus(Long debtorId, ObligationStatus status);

    long countByDebtorId(Long debtorId);

    void deleteByDebtorId(Long debtorId);
}
