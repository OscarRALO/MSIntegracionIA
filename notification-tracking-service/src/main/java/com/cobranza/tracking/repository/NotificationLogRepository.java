package com.cobranza.tracking.repository;

import com.cobranza.tracking.model.NotificationDirection;
import com.cobranza.tracking.model.NotificationLog;
import com.cobranza.tracking.model.NotificationStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface NotificationLogRepository extends JpaRepository<NotificationLog, Long> {

    List<NotificationLog> findAllByOrderByCreatedAtDesc();

    List<NotificationLog> findByDebtorIdOrderByCreatedAtDesc(Long debtorId);

    List<NotificationLog> findByObligationIdOrderByCreatedAtDesc(Long obligationId);

    long countByDirectionAndStatus(NotificationDirection direction, NotificationStatus status);

    long countByDirection(NotificationDirection direction);

    long countByAiGeneratedTrue();

    long countByDebtorIdAndDirection(Long debtorId, NotificationDirection direction);
}
