package com.cobranza.telegram.repository;

import com.cobranza.telegram.model.BotPollingState;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BotPollingStateRepository extends JpaRepository<BotPollingState, Long> {
}
