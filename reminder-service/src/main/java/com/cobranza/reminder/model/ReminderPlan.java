package com.cobranza.reminder.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.LocalDate;

@Entity
@Table(name = "reminder_plans")
public class ReminderPlan {

    @Id
    private Long obligationId;

    @Version
    private Long version;

    @Column(nullable = false)
    private Long debtorId;

    @Column(nullable = false)
    private LocalDate dueDate;

    @Column(columnDefinition = "TEXT")
    private String planningContext;

    protected ReminderPlan() {
    }

    public ReminderPlan(Long obligationId, Long debtorId, LocalDate dueDate, String planningContext) {
        this.obligationId = obligationId;
        revise(debtorId, dueDate, planningContext);
    }

    public void revise(Long debtorId, LocalDate dueDate, String planningContext) {
        this.debtorId = debtorId;
        this.dueDate = dueDate;
        this.planningContext = planningContext;
    }

    public Long getObligationId() {
        return obligationId;
    }

    public boolean matches(Long debtorId, LocalDate dueDate, String planningContext) {
        return this.debtorId.equals(debtorId) && this.dueDate.equals(dueDate)
                && planningContext.equals(this.planningContext);
    }
}
