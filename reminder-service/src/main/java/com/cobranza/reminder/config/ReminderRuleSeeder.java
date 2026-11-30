package com.cobranza.reminder.config;

import com.cobranza.reminder.model.ReminderPhase;
import com.cobranza.reminder.model.ReminderRule;
import com.cobranza.reminder.repository.ReminderRuleRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@ConditionalOnProperty(name = "app.seed-enabled", havingValue = "true", matchIfMissing = true)
public class ReminderRuleSeeder implements CommandLineRunner {

    private final ReminderRuleRepository ruleRepository;

    public ReminderRuleSeeder(ReminderRuleRepository ruleRepository) {
        this.ruleRepository = ruleRepository;
    }

    @Override
    public void run(String... args) {
        if (ruleRepository.count() > 0) {
            return;
        }
        ReminderRule r1 = new ReminderRule();
        r1.setName("Aviso Preventivo (3 días antes)");
        r1.setPhase(ReminderPhase.PRE_VENCIMIENTO);
        r1.setDaysOffset(-3);
        r1.setDefaultHour(9);
        r1.setEnabled(true);
        r1.setDescription("Recordatorio cordial 3 días antes de la fecha de vencimiento");

        ReminderRule r2 = new ReminderRule();
        r2.setName("Recordatorio Día de Vencimiento");
        r2.setPhase(ReminderPhase.DIA_VENCIMIENTO);
        r2.setDaysOffset(0);
        r2.setDefaultHour(10);
        r2.setEnabled(true);
        r2.setDescription("Notificación el mismo día del vencimiento de la obligación");

        ReminderRule r3 = new ReminderRule();
        r3.setName("Seguimiento Mora Temprana (+2 días)");
        r3.setPhase(ReminderPhase.MORA_TEMPRANA);
        r3.setDaysOffset(2);
        r3.setDefaultHour(14);
        r3.setEnabled(true);
        r3.setDescription("Seguimiento posterior al vencimiento con opción de prórroga");

        ReminderRule r4 = new ReminderRule();
        r4.setName("Alerta Mora Crítica (+7 días)");
        r4.setPhase(ReminderPhase.MORA_CRITICA);
        r4.setDaysOffset(7);
        r4.setDefaultHour(18);
        r4.setEnabled(true);
        r4.setDescription("Escalamiento de cobranza tras una semana de retraso");

        ruleRepository.saveAll(List.of(r1, r2, r3, r4));
    }
}
