package com.cobranza.telegram.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "bot_polling_state")
public class BotPollingState {

    @Id
    private Long id = 1L;

    @Column(nullable = false)
    private Long lastUpdateOffset = 0L;

    private Instant updatedAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getLastUpdateOffset() {
        return lastUpdateOffset;
    }

    public void setLastUpdateOffset(Long lastUpdateOffset) {
        this.lastUpdateOffset = lastUpdateOffset;
        this.updatedAt = Instant.now();
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
