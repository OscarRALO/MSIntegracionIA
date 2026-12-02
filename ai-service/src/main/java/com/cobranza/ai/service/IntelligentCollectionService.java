package com.cobranza.ai.service;

import com.cobranza.ai.client.GeminiClient;
import com.cobranza.ai.client.GeminiClient.GeminiCallResult;
import com.cobranza.ai.dto.AiDtos.AiStatusResponse;
import com.cobranza.ai.dto.AiDtos.BehaviorAnalysisRequest;
import com.cobranza.ai.dto.AiDtos.BehaviorAnalysisResponse;
import com.cobranza.ai.dto.AiDtos.Frequency;
import com.cobranza.ai.dto.AiDtos.GenerateMessageRequest;
import com.cobranza.ai.dto.AiDtos.GenerateMessageResponse;
import com.cobranza.ai.dto.AiDtos.ReplyAnalysisRequest;
import com.cobranza.ai.dto.AiDtos.ReplyAnalysisResponse;
import com.cobranza.ai.model.AiInteractionLog;
import com.cobranza.ai.repository.AiInteractionLogRepository;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class IntelligentCollectionService {

    private static final Pattern NUMBER_PATTERN = Pattern.compile("(\\d+)");
    private static final ZoneId COLLECTION_ZONE = ZoneId.of("America/Lima");

    private final GeminiClient geminiClient;
    private final AiInteractionLogRepository logRepository;

    public IntelligentCollectionService(GeminiClient geminiClient,
                                        AiInteractionLogRepository logRepository) {
        this.geminiClient = geminiClient;
        this.logRepository = logRepository;
    }

    public AiStatusResponse getStatus() {
        return new AiStatusResponse(geminiClient.isConfigured(), geminiClient.getModel());
    }

    public List<AiInteractionLog> getRecentLogs() {
        return logRepository.findTop50ByOrderByCreatedAtDesc();
    }

    public GenerateMessageResponse generateReminderMessage(GenerateMessageRequest req) {
        long daysDiff = ChronoUnit.DAYS.between(LocalDate.now(COLLECTION_ZONE), req.dueDate());
        String currency = req.currency() != null && !req.currency().isBlank() ? req.currency() : "USD";
        String risk = req.riskProfile() != null ? req.riskProfile() : "MODERADO";
        String phase = req.reminderPhase() != null ? req.reminderPhase() : resolvePhase(daysDiff);

        String prompt = """
                Eres un especialista en cobranza amigable y efectiva por Telegram.
                Redacta un mensaje breve, claro y respetuoso en español para enviar por Telegram al cliente.
                Datos del cliente y obligación:
                - Nombre: %s
                - Perfil de riesgo: %s
                - Hora preferida actual: %s
                - Concepto: %s
                - Monto: %s %s
                - Fecha de vencimiento: %s (días respecto a hoy: %d)
                - Estado actual: %s
                - Fase del recordatorio: %s
                - Intentos previos: %d

                Incluye al final una breve indicación de que puede responder "YA PAGUE" o "PRORROGA" o usar /estado.
                Responde EXCLUSIVAMENTE un objeto JSON válido con estas claves exactas:
                {
                  "message": "texto del mensaje listo para Telegram",
                  "recommendedTone": "AMIGABLE | RECORDATORIO_FORMAL | URGENTE_RESPETUOSO",
                  "recommendedContactHour": 9,
                  "strategyNote": "justificación breve de por qué este tono y horario"
                }
                """.formatted(
                req.debtorName(),
                risk,
                req.preferredContactHour() != null ? req.preferredContactHour() + ":00" : "9:00",
                req.concept(),
                req.amount(),
                currency,
                req.dueDate(),
                daysDiff,
                req.obligationStatus() != null ? req.obligationStatus() : "PENDIENTE",
                phase,
                req.previousAttempts() != null ? req.previousAttempts() : 0
        );

        GeminiCallResult result = geminiClient.generateJson(prompt);
        if (result.json().isPresent()) {
            JsonNode node = result.json().get();
            String msg = node.path("message").asText("").trim();
            if (!msg.isBlank()) {
                GenerateMessageResponse response = new GenerateMessageResponse(
                        msg,
                        node.path("recommendedTone").asText(resolveTone(risk, daysDiff)),
                        clampHour(node.path("recommendedContactHour").asInt(defaultHour(req.preferredContactHour(), risk))),
                        node.path("strategyNote").asText("Mensaje personalizado generado por Gemini AI"),
                        true,
                        "GEMINI:" + geminiClient.getModel()
                );
                saveLog("GENERATE_MESSAGE", req.debtorId(), req.obligationId(), response.provider(), true,
                        "Fase=" + phase + ", Monto=" + req.amount(), response.message(), null);
                return response;
            }
        }

        GenerateMessageResponse fallback = buildFallbackMessage(req, daysDiff, currency, risk, phase);
        saveLog("GENERATE_MESSAGE", req.debtorId(), req.obligationId(), fallback.provider(), false,
                "Fase=" + phase + ", Monto=" + req.amount(), fallback.message(), result.error());
        return fallback;
    }

    public BehaviorAnalysisResponse analyzeBehavior(BehaviorAnalysisRequest req) {
        String prompt = """
                Analiza el comportamiento de pago de un cliente deudor y recomienda su perfil de riesgo y estrategia de recordatorios.
                Datos del cliente:
                - Nombre: %s
                - Perfil actual: %s
                - Total obligaciones: %d
                - Pagadas: %d
                - Pendientes: %d
                - Vencidas o incumplidas: %d
                - Monto pendiente total: %s
                - Notificaciones enviadas: %d
                - Respuestas recibidas por Telegram: %d
                - Últimos pagos confirmados de la muestra: %d
                - Pagos de la muestra hechos después del vencimiento: %d
                - Hora preferida: %s
                - Hora habitual de respuesta en Telegram (Lima): %s

                Prioriza el historial reciente y utiliza la hora habitual si existe. Considera frecuencia
                BAJA para pagos puntuales, MEDIA para atrasos ocasionales o poco historial,
                y ALTA para atrasos recurrentes. El motor aplica un máximo de 1, 3 o 4 avisos respectivamente.

                Responde EXCLUSIVAMENTE un objeto JSON válido con estas claves:
                {
                  "recommendedRiskProfile": "PUNTUAL | MODERADO | MOROSO",
                  "optimalContactHour": 10,
                  "recommendedFrequency": "BAJA | MEDIA | ALTA",
                  "summary": "análisis breve y accionable en español"
                }
                """.formatted(
                req.fullName(),
                req.currentRiskProfile(),
                req.totalObligations(),
                req.paidCount(),
                req.pendingCount(),
                req.overdueCount(),
                req.totalPendingAmount(),
                req.sentNotificationsCount(),
                req.inboundRepliesCount(),
                req.recentPaidCount(),
                req.recentLateCount(),
                req.preferredContactHour(),
                req.commonReplyHour()
        );

        GeminiCallResult result = geminiClient.generateJson(prompt);
        if (result.json().isPresent()) {
            JsonNode node = result.json().get();
            String profile = normalizeRiskProfile(node.path("recommendedRiskProfile").asText(""));
            Frequency frequency = switch (node.path("recommendedFrequency").asText("").trim().toUpperCase(Locale.ROOT)) {
                case "BAJA" -> Frequency.BAJA;
                case "MEDIA" -> Frequency.MEDIA;
                case "ALTA" -> Frequency.ALTA;
                default -> null;
            };
            if (!profile.isBlank() && frequency != null) {
                BehaviorAnalysisResponse response = new BehaviorAnalysisResponse(
                        profile,
                        clampHour(node.path("optimalContactHour").asInt(behaviorContactHour(req, profile))),
                        frequency,
                        node.path("summary").asText("Análisis generado por Gemini AI."),
                        true,
                        "GEMINI:" + geminiClient.getModel()
                );
                saveLog("ANALYZE_BEHAVIOR", req.debtorId(), null, response.provider(), true,
                        "Pagadas=" + req.paidCount() + ", Vencidas=" + req.overdueCount(),
                        response.recommendedRiskProfile() + " | " + response.summary(), null);
                return response;
            }
        }

        BehaviorAnalysisResponse fallback = buildFallbackBehavior(req);
        saveLog("ANALYZE_BEHAVIOR", req.debtorId(), null, fallback.provider(), false,
                "Pagadas=" + req.paidCount() + ", Vencidas=" + req.overdueCount(),
                fallback.recommendedRiskProfile() + " | " + fallback.summary(), result.error());
        return fallback;
    }

    public ReplyAnalysisResponse analyzeCustomerReply(ReplyAnalysisRequest req) {
        String prompt = """
                Un cliente respondió por Telegram a un bot de recordatorios de pago.
                Clasifica su intención y redacta una respuesta amable y útil en español.
                - Cliente: %s
                - Mensaje del cliente: "%s"
                - Obligaciones activas del cliente: %s

                Intenciones válidas: CONFIRMA_PAGO, SOLICITA_PRORROGA, CONSULTA_SALDO, RECLAMO_O_PROBLEMA, OTRO.
                Responde EXCLUSIVAMENTE un objeto JSON válido con estas claves:
                {
                  "intent": "UNA_DE_LAS_INTENCIONES_VALIDAS",
                  "requestedExtensionDays": null o entero (por ejemplo 3 o 5 si pide prórroga),
                  "mentionedObligationId": null o entero si menciona un ID de obligación,
                  "suggestedReply": "respuesta breve y cordial para enviar por Telegram"
                }
                """.formatted(
                req.debtorName(),
                req.customerMessage(),
                req.activeObligationsSummary() != null ? req.activeObligationsSummary() : "Sin detalle"
        );

        GeminiCallResult result = geminiClient.generateJson(prompt);
        if (result.json().isPresent()) {
            JsonNode node = result.json().get();
            String intent = normalizeIntent(node.path("intent").asText(""));
            if (!intent.isBlank()) {
                Integer days = node.path("requestedExtensionDays").isInt() ? node.path("requestedExtensionDays").asInt() : null;
                Long obId = node.path("mentionedObligationId").isIntegralNumber() ? node.path("mentionedObligationId").asLong() : null;
                String reply = node.path("suggestedReply").asText("Gracias por tu mensaje. Un asesor revisará tu solicitud.");
                ReplyAnalysisResponse response = new ReplyAnalysisResponse(
                        intent,
                        days,
                        obId,
                        reply,
                        true,
                        "GEMINI:" + geminiClient.getModel()
                );
                saveLog("ANALYZE_REPLY", req.debtorId(), obId, response.provider(), true,
                        req.customerMessage(), intent + " -> " + reply, null);
                return response;
            }
        }

        ReplyAnalysisResponse fallback = buildFallbackReply(req);
        saveLog("ANALYZE_REPLY", req.debtorId(), fallback.mentionedObligationId(), fallback.provider(), false,
                req.customerMessage(), fallback.intent() + " -> " + fallback.suggestedReply(), result.error());
        return fallback;
    }

    private GenerateMessageResponse buildFallbackMessage(GenerateMessageRequest req,
                                                         long daysDiff,
                                                         String currency,
                                                         String risk,
                                                         String phase) {
        String tone = resolveTone(risk, daysDiff);
        int hour = defaultHour(req.preferredContactHour(), risk);
        String msg;
        if (daysDiff > 0) {
            msg = String.format(
                    "Hola %s, te recordamos amablemente que tu compromiso '%s' por %s %s vence el %s (en %d día(s)). " +
                            "Si ya realizaste el pago responde 'YA PAGUE', o si necesitas más tiempo escribe 'PRORROGA'.",
                    req.debtorName(), req.concept(), currency, req.amount(), req.dueDate(), daysDiff
            );
        } else if (daysDiff == 0) {
            msg = String.format(
                    "Hola %s, hoy (%s) vence tu pago '%s' por %s %s. " +
                            "Por favor confírmanos respondiendo 'YA PAGUE' una vez efectuado o escribe 'PRORROGA' si requieres acuerdo.",
                    req.debtorName(), req.dueDate(), req.concept(), currency, req.amount()
            );
        } else {
            long overdueDays = Math.abs(daysDiff);
            msg = String.format(
                    "Hola %s, notamos que tu obligación '%s' por %s %s venció hace %d día(s) (%s). " +
                            "Queremos ayudarte a regularizarla: responde 'YA PAGUE' si ya abonaste o 'PRORROGA 3' para solicitar días adicionales.",
                    req.debtorName(), req.concept(), currency, req.amount(), overdueDays, req.dueDate()
            );
        }
        return new GenerateMessageResponse(
                msg,
                tone,
                hour,
                "Regla inteligente local (fase " + phase + ", perfil " + risk + ")",
                false,
                "FALLBACK_RULES"
        );
    }

    private BehaviorAnalysisResponse buildFallbackBehavior(BehaviorAnalysisRequest req) {
        String recommended;
        Frequency frequency;
        String summary;

        if (req.recentLateCount() >= 2 || req.overdueCount() >= 2
                || (req.recentPaidCount() < 3 && "MOROSO".equals(normalizeRiskProfile(req.currentRiskProfile())))) {
            recommended = "MOROSO";
            frequency = Frequency.ALTA;
            summary = "El historial o el perfil indica atrasos recurrentes. Se programará seguimiento después del vencimiento.";
        } else if (req.overdueCount() == 0 && req.recentLateCount() == 0
                && (req.recentPaidCount() >= 3 || "PUNTUAL".equals(normalizeRiskProfile(req.currentRiskProfile())))) {
            recommended = "PUNTUAL";
            frequency = Frequency.BAJA;
            summary = "El historial o el perfil indica pagos puntuales. Se programará un aviso preventivo.";
        } else {
            recommended = "MODERADO";
            frequency = Frequency.MEDIA;
            summary = "Hay poco historial o atrasos ocasionales. Se aplica una frecuencia intermedia.";
        }
        return new BehaviorAnalysisResponse(recommended, behaviorContactHour(req, recommended),
                frequency, summary, false, "FALLBACK_RULES");
    }

    private int behaviorContactHour(BehaviorAnalysisRequest req, String riskProfile) {
        Integer preferred = req.commonReplyHour() != null ? req.commonReplyHour() : req.preferredContactHour();
        return defaultHour(preferred, riskProfile);
    }

    private ReplyAnalysisResponse buildFallbackReply(ReplyAnalysisRequest req) {
        String lower = req.customerMessage().toLowerCase(Locale.ROOT);
        Long mentionedId = extractFirstNumber(lower);

        if (lower.contains("pagu") || lower.contains("pague") || lower.contains("transfer") || lower.contains("abon") || lower.contains("listo")) {
            return new ReplyAnalysisResponse(
                    "CONFIRMA_PAGO",
                    null,
                    mentionedId,
                    "¡Gracias " + req.debtorName() + "! Registramos tu notificación de pago y actualizaremos tu obligación a la brevedad.",
                    false,
                    "FALLBACK_RULES"
            );
        }
        if (lower.contains("prorroga") || lower.contains("prórroga") || lower.contains("plazo") || lower.contains("dias") || lower.contains("días") || lower.contains("despues") || lower.contains("después")) {
            Integer days = extractExtensionDays(lower);
            return new ReplyAnalysisResponse(
                    "SOLICITA_PRORROGA",
                    days,
                    null,
                    "Entendido " + req.debtorName() + ". Podemos gestionar una prórroga de " + days + " día(s) para facilitar tu pago.",
                    false,
                    "FALLBACK_RULES"
            );
        }
        if (lower.contains("saldo") || lower.contains("deuda") || lower.contains("cuanto") || lower.contains("cuánto") || lower.contains("estado")) {
            return new ReplyAnalysisResponse(
                    "CONSULTA_SALDO",
                    null,
                    null,
                    "Claro " + req.debtorName() + ", aquí tienes el resumen actualizado de tus obligaciones pendientes.",
                    false,
                    "FALLBACK_RULES"
            );
        }
        if (lower.contains("error") || lower.contains("reclamo") || lower.contains("incorrect") || lower.contains("problema")) {
            return new ReplyAnalysisResponse(
                    "RECLAMO_O_PROBLEMA",
                    null,
                    mentionedId,
                    "Lamentamos el inconveniente, " + req.debtorName() + ". Hemos registrado tu caso para revisión prioritaria de nuestro equipo.",
                    false,
                    "FALLBACK_RULES"
            );
        }
        return new ReplyAnalysisResponse(
                "OTRO",
                null,
                null,
                "Gracias por escribirnos, " + req.debtorName() + ". Puedes usar /estado para ver tus pagos, escribir 'YA PAGUE' o 'PRORROGA 3'.",
                false,
                "FALLBACK_RULES"
        );
    }

    private Integer extractExtensionDays(String text) {
        Matcher m = NUMBER_PATTERN.matcher(text);
        if (m.find()) {
            int val = Integer.parseInt(m.group(1));
            if (val >= 1 && val <= 30) {
                return val;
            }
        }
        return 3;
    }

    private Long extractFirstNumber(String text) {
        Matcher m = NUMBER_PATTERN.matcher(text);
        if (m.find()) {
            try {
                return Long.parseLong(m.group(1));
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private String resolvePhase(long daysDiff) {
        if (daysDiff > 0) {
            return "PRE_VENCIMIENTO";
        }
        if (daysDiff == 0) {
            return "DIA_VENCIMIENTO";
        }
        return "MORA";
    }

    private String resolveTone(String risk, long daysDiff) {
        if (daysDiff < -3 || "MOROSO".equalsIgnoreCase(risk)) {
            return "URGENTE_RESPETUOSO";
        }
        if (daysDiff <= 0) {
            return "RECORDATORIO_FORMAL";
        }
        return "AMIGABLE";
    }

    private int defaultHour(Integer preferred, String risk) {
        if (preferred != null && preferred >= 7 && preferred <= 21) {
            return preferred;
        }
        return switch (risk.toUpperCase(Locale.ROOT)) {
            case "MOROSO" -> 18;
            case "PUNTUAL" -> 9;
            default -> 14;
        };
    }

    private int clampHour(int hour) {
        return Math.max(7, Math.min(21, hour));
    }

    private String normalizeRiskProfile(String raw) {
        String upper = raw.trim().toUpperCase(Locale.ROOT);
        if (upper.equals("PUNTUAL") || upper.equals("MODERADO") || upper.equals("MOROSO")) {
            return upper;
        }
        return "";
    }

    private String normalizeIntent(String raw) {
        String upper = raw.trim().toUpperCase(Locale.ROOT);
        return switch (upper) {
            case "CONFIRMA_PAGO", "SOLICITA_PRORROGA", "CONSULTA_SALDO", "RECLAMO_O_PROBLEMA", "OTRO" -> upper;
            default -> "";
        };
    }

    private void saveLog(String operationType,
                         Long debtorId,
                         Long obligationId,
                         String provider,
                         boolean usedGemini,
                         String promptSummary,
                         String responseOutput,
                         String errorDetail) {
        AiInteractionLog entry = new AiInteractionLog();
        entry.setOperationType(operationType);
        entry.setDebtorId(debtorId);
        entry.setObligationId(obligationId);
        entry.setProvider(provider);
        entry.setUsedGemini(usedGemini);
        entry.setPromptSummary(promptSummary);
        entry.setResponseOutput(responseOutput);
        entry.setErrorDetail(errorDetail);
        logRepository.save(entry);
    }
}
