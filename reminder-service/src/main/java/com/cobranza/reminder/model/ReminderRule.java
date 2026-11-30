package com.cobranza.reminder.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "reminder_rules")
public class ReminderRule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ReminderPhase phase;

    @Column(nullable = false)
    private Integer daysOffset;

    @Column(nullable = false)
    private Integer defaultHour = 9;

    @Column(nullable = false)
    private boolean enabled = true;

    @Column(length = 300)
    private String description;

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public ReminderPhase getPhase() {
        return phase;
    }

    public void setPhase(ReminderPhase phase) {
        this.phase = phase;
    }

    public Integer getDaysOffset() {
        return daysOffset;
    }

    public void setDaysOffset(Integer daysOffset) {
        this.daysOffset = daysOffset;
    }

    public Integer getDefaultHour() {
        return defaultHour;
    }

    public void setDefaultHour(Integer defaultHour) {
        this.defaultHour = defaultHour;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }
}
