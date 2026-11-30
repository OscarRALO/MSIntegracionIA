package com.cobranza.ai.repository;

import com.cobranza.ai.model.AiInteractionLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AiInteractionLogRepository extends JpaRepository<AiInteractionLog, Long> {

    List<AiInteractionLog> findTop50ByOrderByCreatedAtDesc();

    List<AiInteractionLog> findByDebtorIdOrderByCreatedAtDesc(Long debtorId);
}
