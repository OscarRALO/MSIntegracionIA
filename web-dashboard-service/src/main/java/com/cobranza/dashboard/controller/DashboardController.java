package com.cobranza.dashboard.controller;

import com.cobranza.dashboard.client.PlatformGatewayClient;
import com.cobranza.dashboard.dto.DashboardDtos.*;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Controller
public class DashboardController {

    private final PlatformGatewayClient gateway;

    public DashboardController(PlatformGatewayClient gateway) {
        this.gateway = gateway;
    }

    @GetMapping("/")
    public String index(Model model) {
        List<DebtorView> debtors = gateway.findDebtors(null);
        List<ObligationView> obligations = gateway.findObligations(null, null);
        List<ReminderView> reminders = gateway.findReminders(null);
        TrackingSummaryView trackingSummary = gateway.getTrackingSummary();

        long pendingCount = obligations.stream()
                .filter(o -> "PENDIENTE".equals(o.status()) || "PRORROGA".equals(o.status()))
                .count();
        long overdueCount = obligations.stream()
                .filter(o -> "VENCIDO".equals(o.status()) || "INCUMPLIDO".equals(o.status()))
                .count();
        long paidCount = obligations.stream()
                .filter(o -> "PAGADO".equals(o.status()))
                .count();
        BigDecimal totalPendingAmount = obligations.stream()
                .filter(o -> !"PAGADO".equals(o.status()))
                .map(ObligationView::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        long scheduledReminders = reminders.stream().filter(r -> "PROGRAMADO".equals(r.status())).count();
        long sentReminders = reminders.stream().filter(r -> "ENVIADO".equals(r.status())).count();

        model.addAttribute("activePage", "home");
        model.addAttribute("debtorCount", debtors.size());
        model.addAttribute("linkedTelegramCount", debtors.stream().filter(d -> d.telegramChatId() != null && !d.telegramChatId().isBlank()).count());
        model.addAttribute("pendingCount", pendingCount);
        model.addAttribute("overdueCount", overdueCount);
        model.addAttribute("paidCount", paidCount);
        model.addAttribute("totalPendingAmount", totalPendingAmount);
        model.addAttribute("scheduledReminders", scheduledReminders);
        model.addAttribute("sentReminders", sentReminders);
        model.addAttribute("trackingSummary", trackingSummary);
        model.addAttribute("servicesHealth", gateway.getServicesHealth());
        model.addAttribute("aiStatus", gateway.getAiStatus().orElse(new AiStatusView(false, "no disponible")));
        model.addAttribute("botStatus", gateway.getBotStatus().orElse(new BotStatusView(false, false, "", 0)));
        model.addAttribute("obligations", obligations.stream().limit(10).toList());
        return "index";
    }

    @GetMapping("/debtors")
    public String debtors(@RequestParam(required = false) String search,
                          @RequestParam(required = false) Long editId,
                          @RequestParam(required = false) Long selectedDebtorId,
                          Model model) {
        List<DebtorView> debtors = gateway.findDebtors(search);
        DebtorView editingDebtor = editId != null ? gateway.findDebtor(editId).orElse(null) : null;
        List<ObligationView> obligations = gateway.findObligations(null, selectedDebtorId);

        model.addAttribute("activePage", "debtors");
        model.addAttribute("search", search);
        model.addAttribute("debtors", debtors);
        model.addAttribute("editingDebtor", editingDebtor);
        model.addAttribute("selectedDebtorId", selectedDebtorId);
        model.addAttribute("obligations", obligations);
        return "debtors";
    }

    @PostMapping("/debtors/save")
    public String saveDebtor(@RequestParam(required = false) Long id,
                             @RequestParam String fullName,
                             @RequestParam String documentNumber,
                             @RequestParam(required = false) String email,
                             @RequestParam(required = false) String phone,
                             @RequestParam(required = false) String telegramChatId,
                             @RequestParam(required = false) String riskProfile,
                             @RequestParam(required = false) Integer preferredContactHour,
                             @RequestParam(required = false) String notes,
                             RedirectAttributes ra) {
        try {
            gateway.saveDebtor(id, fullName, documentNumber, email, phone, telegramChatId, riskProfile, preferredContactHour, notes);
            ra.addFlashAttribute("successMessage", id == null ? "Cliente deudor registrado." : "Cliente deudor actualizado.");
        } catch (Exception ex) {
            ra.addFlashAttribute("errorMessage", "Error guardando deudor: " + ex.getMessage());
        }
        return "redirect:/debtors";
    }

    @PostMapping("/debtors/{id}/delete")
    public String deleteDebtor(@PathVariable Long id, RedirectAttributes ra) {
        try {
            gateway.deleteDebtor(id);
            ra.addFlashAttribute("successMessage", "Cliente deudor eliminado.");
        } catch (Exception ex) {
            ra.addFlashAttribute("errorMessage", "No se pudo eliminar: " + ex.getMessage());
        }
        return "redirect:/debtors";
    }

    @PostMapping("/debtors/{id}/analyze-ai")
    public String analyzeDebtorAi(@PathVariable Long id, RedirectAttributes ra) {
        Optional<BehaviorAnalysisView> result = gateway.analyzeAndApplyDebtorBehavior(id);
        if (result.isPresent()) {
            BehaviorAnalysisView a = result.get();
            ra.addFlashAttribute("successMessage",
                    "Análisis IA (" + a.provider() + "): Perfil recomendado " + a.recommendedRiskProfile() +
                            ", hora óptima " + a.optimalContactHour() + ":00. " + a.summary());
        } else {
            ra.addFlashAttribute("errorMessage", "No fue posible ejecutar el análisis de comportamiento con IA.");
        }
        return "redirect:/debtors";
    }

    @PostMapping("/obligations/create")
    public String createObligation(@RequestParam Long debtorId,
                                   @RequestParam String concept,
                                   @RequestParam BigDecimal amount,
                                   @RequestParam(defaultValue = "USD") String currency,
                                   @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dueDate,
                                   @RequestParam(required = false) String notes,
                                   RedirectAttributes ra) {
        try {
            gateway.createObligation(debtorId, concept, amount, currency, dueDate, notes);
            ra.addFlashAttribute("successMessage", "Obligación de pago registrada.");
        } catch (Exception ex) {
            ra.addFlashAttribute("errorMessage", "Error registrando obligación: " + ex.getMessage());
        }
        return "redirect:/debtors";
    }

    @PostMapping("/obligations/{id}/pay")
    public String payObligation(@PathVariable Long id, RedirectAttributes ra) {
        try {
            gateway.markObligationPaid(id);
            ra.addFlashAttribute("successMessage", "Obligación #" + id + " marcada como PAGADA.");
        } catch (Exception ex) {
            ra.addFlashAttribute("errorMessage", "Error actualizando pago: " + ex.getMessage());
        }
        return "redirect:/debtors";
    }

    @PostMapping("/obligations/{id}/extend")
    public String extendObligation(@PathVariable Long id,
                                   @RequestParam(defaultValue = "3") int extraDays,
                                   RedirectAttributes ra) {
        try {
            gateway.extendObligation(id, extraDays, "Prórroga desde panel");
            ra.addFlashAttribute("successMessage", "Obligación #" + id + " prorrogada +" + extraDays + " días.");
        } catch (Exception ex) {
            ra.addFlashAttribute("errorMessage", "Error prorrogando obligación: " + ex.getMessage());
        }
        return "redirect:/debtors";
    }

    @PostMapping("/obligations/{id}/delete")
    public String deleteObligation(@PathVariable Long id, RedirectAttributes ra) {
        try {
            gateway.deleteObligation(id);
            ra.addFlashAttribute("successMessage", "Obligación eliminada.");
        } catch (Exception ex) {
            ra.addFlashAttribute("errorMessage", "Error eliminando obligación: " + ex.getMessage());
        }
        return "redirect:/debtors";
    }

    // --- Reminders ---

    @GetMapping("/reminders")
    public String reminders(@RequestParam(required = false) String status, Model model) {
        model.addAttribute("activePage", "reminders");
        model.addAttribute("selectedStatus", status);
        model.addAttribute("reminders", gateway.findReminders(status));
        model.addAttribute("rules", gateway.findRules());
        model.addAttribute("obligations", gateway.findObligations(null, null));
        return "reminders";
    }

    @PostMapping("/reminders/sync")
    public String syncReminders(@RequestParam(defaultValue = "/reminders") String back, RedirectAttributes ra) {
        Map<String, Integer> res = gateway.syncReminders();
        ra.addFlashAttribute("successMessage",
                "Sincronización completada: " + res.getOrDefault("createdReminders", 0) +
                        " recordatorios nuevos, " + res.getOrDefault("reconciledCount", 0) + " actualizados.");
        return "redirect:" + back;
    }

    @PostMapping("/reminders/process-due")
    public String processDue(@RequestParam(defaultValue = "/reminders") String back, RedirectAttributes ra) {
        int processed = gateway.processDueReminders();
        ra.addFlashAttribute("successMessage", "Cola procesada: " + processed + " recordatorio(s) despachado(s).");
        return "redirect:" + back;
    }

    @PostMapping("/actions/refresh-overdue")
    public String refreshOverdue(RedirectAttributes ra) {
        int count = gateway.refreshOverdue();
        gateway.reconcileReminders();
        ra.addFlashAttribute("successMessage", "Revisión de vencimientos completada: " + count + " obligación(es) vencida(s).");
        return "redirect:/";
    }

    @PostMapping("/reminders/create")
    public String createReminder(@RequestParam Long obligationId,
                                 @RequestParam(defaultValue = "PERSONALIZADO") String phase,
                                 @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime scheduledFor,
                                 @RequestParam(required = false) String customMessage,
                                 RedirectAttributes ra) {
        try {
            gateway.createReminder(obligationId, phase, scheduledFor, customMessage);
            ra.addFlashAttribute("successMessage", "Recordatorio programado correctamente.");
        } catch (Exception ex) {
            ra.addFlashAttribute("errorMessage", "Error creando recordatorio: " + ex.getMessage());
        }
        return "redirect:/reminders";
    }

    @PostMapping("/reminders/{id}/update")
    public String updateReminder(@PathVariable Long id,
                                 @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime scheduledFor,
                                 @RequestParam(required = false) String generatedMessage,
                                 RedirectAttributes ra) {
        try {
            gateway.updateReminder(id, scheduledFor, generatedMessage);
            ra.addFlashAttribute("successMessage", "Recordatorio #" + id + " actualizado.");
        } catch (Exception ex) {
            ra.addFlashAttribute("errorMessage", "Error actualizando recordatorio: " + ex.getMessage());
        }
        return "redirect:/reminders";
    }

    @PostMapping("/reminders/{id}/generate-ai")
    public String generateAi(@PathVariable Long id, RedirectAttributes ra) {
        try {
            gateway.generateReminderAiDraft(id);
            ra.addFlashAttribute("successMessage", "Mensaje personalizado con IA generado para recordatorio #" + id + ".");
        } catch (Exception ex) {
            ra.addFlashAttribute("errorMessage", "Error generando mensaje IA: " + ex.getMessage());
        }
        return "redirect:/reminders";
    }

    @PostMapping("/reminders/{id}/send-now")
    public String sendNow(@PathVariable Long id, RedirectAttributes ra) {
        try {
            ReminderView r = gateway.sendReminderNow(id);
            if ("ENVIADO".equals(r.status())) {
                ra.addFlashAttribute("successMessage", "Recordatorio #" + id + " enviado por Telegram a " + r.debtorName() + ".");
            } else if ("PAGADO".equals(r.status())) {
                ra.addFlashAttribute("successMessage", "La obligación ya estaba pagada; el recordatorio #" + id + " pasó a PAGADO.");
            } else {
                ra.addFlashAttribute("errorMessage", "Envío con error en recordatorio #" + id + ": " + r.lastError());
            }
        } catch (Exception ex) {
            ra.addFlashAttribute("errorMessage", "Error enviando recordatorio: " + ex.getMessage());
        }
        return "redirect:/reminders";
    }

    @PostMapping("/reminders/{id}/cancel")
    public String cancelReminder(@PathVariable Long id, RedirectAttributes ra) {
        gateway.cancelReminder(id);
        ra.addFlashAttribute("successMessage", "Recordatorio #" + id + " cancelado.");
        return "redirect:/reminders";
    }

    @PostMapping("/reminders/{id}/delete")
    public String deleteReminder(@PathVariable Long id, RedirectAttributes ra) {
        gateway.deleteReminder(id);
        ra.addFlashAttribute("successMessage", "Recordatorio eliminado.");
        return "redirect:/reminders";
    }

    @PostMapping("/reminder-rules/create")
    public String createRule(@RequestParam String name,
                             @RequestParam String phase,
                             @RequestParam Integer daysOffset,
                             @RequestParam(defaultValue = "9") Integer defaultHour,
                             @RequestParam(required = false) String description,
                             RedirectAttributes ra) {
        try {
            gateway.createRule(name, phase, daysOffset, defaultHour, description);
            ra.addFlashAttribute("successMessage", "Regla de automatización agregada.");
        } catch (Exception ex) {
            ra.addFlashAttribute("errorMessage", "Error creando regla: " + ex.getMessage());
        }
        return "redirect:/reminders";
    }

    @PostMapping("/reminder-rules/{id}/toggle")
    public String toggleRule(@PathVariable Long id, RedirectAttributes ra) {
        gateway.toggleRule(id);
        ra.addFlashAttribute("successMessage", "Estado de regla actualizado.");
        return "redirect:/reminders";
    }

    // --- Tracking & Telegram Simulator ---

    @GetMapping("/tracking")
    public String tracking(@RequestParam(required = false) String direction,
                           @RequestParam(required = false) String status,
                           Model model) {
        model.addAttribute("activePage", "tracking");
        model.addAttribute("direction", direction);
        model.addAttribute("status", status);
        model.addAttribute("logs", gateway.findTrackingLogs(direction, status));
        model.addAttribute("summary", gateway.getTrackingSummary());
        model.addAttribute("aiLogs", gateway.getAiLogs());
        model.addAttribute("botStatus", gateway.getBotStatus().orElse(new BotStatusView(false, false, "", 0)));
        model.addAttribute("debtors", gateway.findDebtors(null));
        return "tracking";
    }

    @PostMapping("/tracking/simulate-telegram")
    public String simulateTelegram(@RequestParam String chatId,
                                   @RequestParam(required = false) String username,
                                   @RequestParam String text,
                                   RedirectAttributes ra) {
        Optional<SimulateResponseView> res = gateway.simulateTelegramIncoming(chatId, username, text);
        if (res.isPresent()) {
            SimulateResponseView sim = res.get();
            ra.addFlashAttribute("simResult", sim);
            ra.addFlashAttribute("successMessage",
                    "Interacción procesada (Intención: " + sim.detectedIntent() + ")");
        } else {
            ra.addFlashAttribute("errorMessage", "No se pudo comunicar con telegram-service.");
        }
        return "redirect:/tracking";
    }
}
