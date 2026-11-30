package com.cobranza.debtor.config;

import com.cobranza.debtor.model.Debtor;
import com.cobranza.debtor.model.ObligationStatus;
import com.cobranza.debtor.model.PaymentObligation;
import com.cobranza.debtor.model.RiskProfile;
import com.cobranza.debtor.repository.DebtorRepository;
import com.cobranza.debtor.repository.PaymentObligationRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@Component
@ConditionalOnProperty(name = "app.seed-enabled", havingValue = "true", matchIfMissing = true)
public class DataSeeder implements CommandLineRunner {

    private final DebtorRepository debtorRepository;
    private final PaymentObligationRepository obligationRepository;

    public DataSeeder(DebtorRepository debtorRepository,
                      PaymentObligationRepository obligationRepository) {
        this.debtorRepository = debtorRepository;
        this.obligationRepository = obligationRepository;
    }

    @Override
    public void run(String... args) {
        if (debtorRepository.count() > 0) {
            return;
        }

        Debtor ana = new Debtor();
        ana.setFullName("Ana Lucía Mendoza");
        ana.setDocumentNumber("1001234567");
        ana.setEmail("ana.mendoza@ejemplo.com");
        ana.setPhone("+57 300 111 2233");
        ana.setLinkCode("PAY-1001");
        ana.setRiskProfile(RiskProfile.PUNTUAL);
        ana.setPreferredContactHour(9);
        ana.setNotes("Cliente recurrente con historial favorable");

        Debtor carlos = new Debtor();
        carlos.setFullName("Carlos Eduardo Rojas");
        carlos.setDocumentNumber("1009876543");
        carlos.setEmail("carlos.rojas@ejemplo.com");
        carlos.setPhone("+57 310 444 5566");
        carlos.setLinkCode("PAY-1002");
        carlos.setRiskProfile(RiskProfile.MODERADO);
        carlos.setPreferredContactHour(14);
        carlos.setNotes("Suele pagar tras primer recordatorio");

        Debtor maria = new Debtor();
        maria.setFullName("María Fernanda Silva");
        maria.setDocumentNumber("1005556677");
        maria.setEmail("maria.silva@ejemplo.com");
        maria.setPhone("+57 320 777 8899");
        maria.setLinkCode("PAY-1003");
        maria.setRiskProfile(RiskProfile.MOROSO);
        maria.setPreferredContactHour(18);
        maria.setNotes("Requiere seguimiento cercano y prórrogas acordadas");

        List<Debtor> savedDebtors = debtorRepository.saveAll(List.of(ana, carlos, maria));
        ana = savedDebtors.get(0);
        carlos = savedDebtors.get(1);
        maria = savedDebtors.get(2);

        LocalDate today = LocalDate.now();

        PaymentObligation ob1 = new PaymentObligation();
        ob1.setDebtor(ana);
        ob1.setConcept("Cuota Mensual Servicio Cloud - Mayo");
        ob1.setAmount(new BigDecimal("120.00"));
        ob1.setCurrency("USD");
        ob1.setDueDate(today.plusDays(3));
        ob1.setStatus(ObligationStatus.PENDIENTE);
        ob1.setNotes("Próximo vencimiento en 3 días");

        PaymentObligation ob2 = new PaymentObligation();
        ob2.setDebtor(ana);
        ob2.setConcept("Cuota Mensual Servicio Cloud - Abril");
        ob2.setAmount(new BigDecimal("120.00"));
        ob2.setCurrency("USD");
        ob2.setDueDate(today.minusDays(27));
        ob2.setStatus(ObligationStatus.PAGADO);
        ob2.setPaidAt(Instant.now().minusSeconds(86400L * 28));

        PaymentObligation ob3 = new PaymentObligation();
        ob3.setDebtor(carlos);
        ob3.setConcept("Factura #F-2045 Licencias Corporativas");
        ob3.setAmount(new BigDecimal("350.50"));
        ob3.setCurrency("USD");
        ob3.setDueDate(today);
        ob3.setStatus(ObligationStatus.PENDIENTE);
        ob3.setNotes("Vence hoy");

        PaymentObligation ob4 = new PaymentObligation();
        ob4.setDebtor(maria);
        ob4.setConcept("Crédito Comercial Cuota #4");
        ob4.setAmount(new BigDecimal("480.00"));
        ob4.setCurrency("USD");
        ob4.setDueDate(today.minusDays(4));
        ob4.setStatus(ObligationStatus.VENCIDO);
        ob4.setNotes("Pendiente de contacto por Telegram");

        obligationRepository.saveAll(List.of(ob1, ob2, ob3, ob4));
    }
}
