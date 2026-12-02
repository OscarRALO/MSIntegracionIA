package com.cobranza.reminder.repository;

import com.cobranza.reminder.model.ReminderPlan;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReminderPlanRepository extends JpaRepository<ReminderPlan, Long> {
}
