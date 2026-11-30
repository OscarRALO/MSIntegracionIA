package com.cobranza.telegram.repository;

import com.cobranza.telegram.model.TelegramMessageRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TelegramMessageRepository extends JpaRepository<TelegramMessageRecord, Long> {

    List<TelegramMessageRecord> findTop50ByOrderByCreatedAtDesc();
}
