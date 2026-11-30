package com.cobranza.reminder.repository;

import com.cobranza.reminder.model.ReminderRule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ReminderRuleRepository extends JpaRepository<ReminderRule, Long> {

    List<ReminderRule> findByEnabledTrueOrderByDaysOffsetAsc();

    List<ReminderRule> findAllByOrderByDaysOffsetAsc();
}
