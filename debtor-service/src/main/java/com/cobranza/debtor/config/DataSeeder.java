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
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static com.cobranza.debtor.model.ObligationStatus.PAGADO;
import static com.cobranza.debtor.model.ObligationStatus.PENDIENTE;
import static com.cobranza.debtor.model.ObligationStatus.PRORROGA;
import static com.cobranza.debtor.model.ObligationStatus.VENCIDO;
import static com.cobranza.debtor.model.RiskProfile.MODERADO;
import static com.cobranza.debtor.model.RiskProfile.MOROSO;
import static com.cobranza.debtor.model.RiskProfile.PUNTUAL;

@Component
@ConditionalOnProperty(name = "app.seed-enabled", havingValue = "true", matchIfMissing = true)
public class DataSeeder implements CommandLineRunner {

    private static final ZoneId LIMA = ZoneId.of("America/Lima");

    private static final List<DemoDebtor> DEMO_DEBTORS = List.of(
            new DemoDebtor("PAY-1001", "Ana Lucía Mendoza", "1001234567", "ana.mendoza@ejemplo.com",
                    "+57 300 111 2233", PUNTUAL, 9, "Suele pagar antes del vencimiento.", List.of(
                    paid("Cuota Mensual Servicio Cloud - Marzo", "120.00", -57, -2),
                    paid("Cuota Mensual Servicio Cloud - Abril", "120.00", -27, -1),
                    outstanding("Cuota Mensual Servicio Cloud - Mayo", "120.00", 3, PENDIENTE))),
            new DemoDebtor("PAY-1002", "Carlos Eduardo Rojas", "1009876543", "carlos.rojas@ejemplo.com",
                    "+57 310 444 5566", MODERADO, 14, "Alterna pagos puntuales y atrasos cortos.", List.of(
                    paid("Factura de soporte de licencias", "320.00", -60, 0),
                    paid("Factura de renovación de licencias", "350.50", -30, 3),
                    outstanding("Factura #F-2045 Licencias Corporativas", "350.50", 0, PENDIENTE))),
            new DemoDebtor("PAY-1003", "María Fernanda Silva", "1005556677", "maria.silva@ejemplo.com",
                    "+57 320 777 8899", MOROSO, 18, "Ha pagado con atraso en más de una ocasión.", List.of(
                    paid("Crédito Comercial Cuota #2", "480.00", -64, 6),
                    paid("Crédito Comercial Cuota #3", "480.00", -34, 8),
                    outstanding("Crédito Comercial Cuota #4", "480.00", -4, VENCIDO))),
            new DemoDebtor("PAY-1004", "Valeria Torres Paredes", "DEMO-1004", "valeria.torres@example.invalid",
                    null, PUNTUAL, 10, "Paga puntualmente su plan de mantenimiento.", List.of(
                    paid("Plan de mantenimiento · cuota 1", "185.00", -54, -3),
                    paid("Plan de mantenimiento · cuota 2", "185.00", -24, 0),
                    outstanding("Plan de mantenimiento · cuota 3", "185.00", 6, PENDIENTE))),
            new DemoDebtor("PAY-1005", "Diego Quispe Navarro", "DEMO-1005", "diego.quispe@example.invalid",
                    null, MODERADO, 13, "Tiene una prórroga acordada para la cuota actual.", List.of(
                    paid("Financiamiento de equipo · cuota 4", "295.00", -55, 2),
                    paid("Financiamiento de equipo · cuota 5", "295.00", -25, 0),
                    outstanding("Financiamiento de equipo · cuota 6", "295.00", 5, PRORROGA))),
            new DemoDebtor("PAY-1006", "Luciana Vega Salazar", "DEMO-1006", "luciana.vega@example.invalid",
                    null, MOROSO, 19, "El historial registra atrasos en dos cuotas consecutivas.", List.of(
                    paid("Crédito de capital · cuota 1", "560.00", -63, 7),
                    paid("Crédito de capital · cuota 2", "560.00", -33, 5),
                    outstanding("Crédito de capital · cuota 3", "560.00", -3, VENCIDO))),
            new DemoDebtor("PAY-1007", "Mateo Ramos Huamán", "DEMO-1007", "mateo.ramos@example.invalid",
                    null, PUNTUAL, 8, "Prefiere avisos por la mañana y paga antes de la fecha.", List.of(
                    paid("Servicio de conectividad · mes 1", "96.90", -51, -4),
                    paid("Servicio de conectividad · mes 2", "96.90", -21, -2),
                    outstanding("Servicio de conectividad · mes 3", "96.90", 9, PENDIENTE))),
            new DemoDebtor("PAY-1008", "Camila Flores Medina", "DEMO-1008", "camila.flores@example.invalid",
                    null, MODERADO, 17, "Tiene un atraso reciente y una nueva cuota pendiente.", List.of(
                    paid("Pedido comercial · factura 101", "240.00", -56, 1),
                    paid("Pedido comercial · factura 102", "360.00", -26, -1),
                    outstanding("Pedido comercial · factura 103", "310.00", 4, PENDIENTE))));

    private final DebtorRepository debtorRepository;
    private final PaymentObligationRepository obligationRepository;

    public DataSeeder(DebtorRepository debtorRepository, PaymentObligationRepository obligationRepository) {
        this.debtorRepository = debtorRepository;
        this.obligationRepository = obligationRepository;
    }

    @Override
    @Transactional
    public void run(String... args) {
        LocalDate today = LocalDate.now(LIMA);
        for (DemoDebtor demo : DEMO_DEBTORS) {
            findOrCreateDemoDebtor(demo).ifPresent(debtor -> addMissingObligations(debtor, demo, today));
        }
    }

    private Optional<Debtor> findOrCreateDemoDebtor(DemoDebtor demo) {
        Optional<Debtor> byCode = debtorRepository.findByLinkCodeIgnoreCase(demo.code());
        if (byCode.isPresent()) {
            return byCode.filter(debtor -> demo.documentNumber().equals(debtor.getDocumentNumber()));
        }
        if (debtorRepository.findByDocumentNumber(demo.documentNumber()).isPresent()) {
            return Optional.empty();
        }

        Debtor debtor = new Debtor();
        debtor.setLinkCode(demo.code());
        debtor.setFullName(demo.name());
        debtor.setDocumentNumber(demo.documentNumber());
        debtor.setEmail(demo.email());
        debtor.setPhone(demo.phone());
        debtor.setRiskProfile(demo.risk());
        debtor.setPreferredContactHour(demo.hour());
        debtor.setNotes(demo.notes());
        return Optional.of(debtorRepository.save(debtor));
    }

    private void addMissingObligations(Debtor debtor, DemoDebtor demo, LocalDate today) {
        Set<String> existingConcepts = obligationRepository.findByDebtorIdWithDebtor(debtor.getId()).stream()
                .map(PaymentObligation::getConcept).collect(Collectors.toSet());
        List<PaymentObligation> missing = demo.obligations().stream()
                .filter(entry -> !existingConcepts.contains(entry.concept()))
                .map(entry -> createObligation(debtor, entry, today))
                .toList();
        obligationRepository.saveAll(missing);
    }

    private PaymentObligation createObligation(Debtor debtor, DemoObligation demo, LocalDate today) {
        LocalDate dueDate = today.plusDays(demo.daysUntilDue());
        PaymentObligation obligation = new PaymentObligation();
        obligation.setDebtor(debtor);
        obligation.setConcept(demo.concept());
        obligation.setAmount(demo.amount());
        obligation.setDueDate(dueDate);
        obligation.setStatus(demo.status());
        if (demo.paymentDelayDays() != null) {
            obligation.setPaidAt(dueDate.plusDays(demo.paymentDelayDays()).atTime(12, 0).atZone(LIMA).toInstant());
        }
        return obligation;
    }

    private static DemoObligation paid(String concept, String amount, int daysUntilDue, int paymentDelayDays) {
        return new DemoObligation(concept, new BigDecimal(amount), daysUntilDue, PAGADO, paymentDelayDays);
    }

    private static DemoObligation outstanding(String concept, String amount, int daysUntilDue, ObligationStatus status) {
        return new DemoObligation(concept, new BigDecimal(amount), daysUntilDue, status, null);
    }

    private record DemoDebtor(String code, String name, String documentNumber, String email, String phone, RiskProfile risk,
                              int hour, String notes, List<DemoObligation> obligations) {
    }

    private record DemoObligation(String concept, BigDecimal amount, int daysUntilDue, ObligationStatus status,
                                  Integer paymentDelayDays) {
    }
}
