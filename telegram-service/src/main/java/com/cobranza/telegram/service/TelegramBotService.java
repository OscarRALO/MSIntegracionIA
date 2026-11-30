package com.cobranza.telegram.service;

import com.cobranza.telegram.client.BackendClients;
import com.cobranza.telegram.client.TelegramBotApiClient;
import com.cobranza.telegram.client.TelegramBotApiClient.TelegramSendResult;
import com.cobranza.telegram.client.TelegramBotApiClient.TelegramUpdate;
import com.cobranza.telegram.dto.TelegramDtos.AiReplyResult;
import com.cobranza.telegram.dto.TelegramDtos.BotStatusResponse;
import com.cobranza.telegram.dto.TelegramDtos.DebtorDto;
import com.cobranza.telegram.dto.TelegramDtos.ObligationDto;
import com.cobranza.telegram.dto.TelegramDtos.SendMessageRequest;
import com.cobranza.telegram.dto.TelegramDtos.SendMessageResponse;
import com.cobranza.telegram.dto.TelegramDtos.SimulateIncomingRequest;
import com.cobranza.telegram.dto.TelegramDtos.SimulateIncomingResponse;
import com.cobranza.telegram.model.BotPollingState;
import com.cobranza.telegram.model.TelegramMessageRecord;
import com.cobranza.telegram.repository.BotPollingStateRepository;
import com.cobranza.telegram.repository.TelegramMessageRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
public class TelegramBotService {

    private final TelegramBotApiClient botApiClient;
    private final BackendClients backendClients;
    private final TelegramMessageRepository messageRepository;
    private final BotPollingStateRepository pollingStateRepository;

    public TelegramBotService(TelegramBotApiClient botApiClient,
                              BackendClients backendClients,
                              TelegramMessageRepository messageRepository,
                              BotPollingStateRepository pollingStateRepository) {
        this.botApiClient = botApiClient;
        this.backendClients = backendClients;
        this.messageRepository = messageRepository;
        this.pollingStateRepository = pollingStateRepository;
    }

    public BotStatusResponse getStatus() {
        long offset = pollingStateRepository.findById(1L)
                .map(BotPollingState::getLastUpdateOffset)
                .orElse(0L);
        return new BotStatusResponse(
                botApiClient.isConfigured(),
                botApiClient.isPollingEnabled(),
                botApiClient.getUsername(),
                offset
        );
    }

    public List<TelegramMessageRecord> getRecentMessages() {
        return messageRepository.findTop50ByOrderByCreatedAtDesc();
    }

    public SendMessageResponse sendOutbound(SendMessageRequest request) {
        TelegramSendResult result = botApiClient.sendMessage(request.chatId(), request.message());
        saveMessageRecord(
                request.chatId(),
                null,
                "OUTBOUND",
                result.success() ? "SENT" : "FAILED",
                request.message(),
                result.messageId(),
                result.error()
        );
        return new SendMessageResponse(result.success(), result.messageId(), result.error());
    }

    @Scheduled(fixedDelay = 5000)
    public void pollTelegramUpdates() {
        if (!botApiClient.isConfigured() || !botApiClient.isPollingEnabled()) {
            return;
        }
        BotPollingState state = pollingStateRepository.findById(1L).orElseGet(() -> {
            BotPollingState s = new BotPollingState();
            s.setId(1L);
            s.setLastUpdateOffset(0L);
            return pollingStateRepository.save(s);
        });

        List<TelegramUpdate> updates = botApiClient.getUpdates(state.getLastUpdateOffset());
        if (updates.isEmpty()) {
            return;
        }

        long maxUpdateId = state.getLastUpdateOffset();
        for (TelegramUpdate update : updates) {
            if (update.chatId() != null && update.text() != null && !update.text().isBlank()) {
                handleIncomingMessage(update.chatId(), update.username(), update.text(), false);
            }
            if (update.updateId() >= maxUpdateId) {
                maxUpdateId = update.updateId() + 1;
            }
        }
        state.setLastUpdateOffset(maxUpdateId);
        pollingStateRepository.save(state);
    }

    public SimulateIncomingResponse simulateIncoming(SimulateIncomingRequest request) {
        return handleIncomingMessage(request.chatId(), request.username(), request.text(), true);
    }

    private SimulateIncomingResponse handleIncomingMessage(String chatId,
                                                         String username,
                                                         String text,
                                                         boolean simulationMode) {
        String trimmed = text.trim();
        saveMessageRecord(chatId, username, "INBOUND", "RECEIVED", trimmed, null, null);

        Optional<DebtorDto> debtorOpt = backendClients.findDebtorByChatId(chatId);
        String reply;
        String intent = "COMANDO";
        Long relatedObligationId = null;

        if (trimmed.startsWith("/start")) {
            reply = "¡Bienvenido al asistente de recordatorios de pago!\n" +
                    "Para vincular tu cuenta escribe:\n" +
                    "/vincular TU_CODIGO (ejemplo: /vincular PAY-1001)\n\n" +
                    "Comandos disponibles:\n" +
                    "/estado - Consultar obligaciones pendientes\n" +
                    "/pagar ID - Confirmar pago de una obligación\n" +
                    "/prorroga ID DIAS - Solicitar prórroga";
            intent = "START";
        } else if (trimmed.toLowerCase().startsWith("/vincular")) {
            intent = "VINCULAR";
            String[] parts = trimmed.split("\\s+");
            if (parts.length < 2) {
                reply = "Por favor indica tu código de vinculación. Ejemplo: /vincular PAY-1001";
            } else {
                Optional<DebtorDto> linked = backendClients.linkTelegram(parts[1], chatId, username);
                if (linked.isPresent()) {
                    DebtorDto d = linked.get();
                    debtorOpt = Optional.of(d);
                    reply = "¡Cuenta vinculada exitosamente, " + d.fullName() + "! " +
                            "Ya puedes consultar tus obligaciones con /estado.";
                } else {
                    reply = "No encontramos ningún cliente con el código '" + parts[1] + "'. Verifica e intenta nuevamente.";
                }
            }
        } else if (debtorOpt.isEmpty()) {
            intent = "NO_VINCULADO";
            reply = "Tu chat aún no está vinculado a un cliente. Envía /vincular TU_CODIGO (por ejemplo: /vincular PAY-1001).";
        } else {
            DebtorDto debtor = debtorOpt.get();
            List<ObligationDto> obligations = backendClients.findObligationsByDebtor(debtor.id());
            List<ObligationDto> active = obligations.stream()
                    .filter(o -> !"PAGADO".equalsIgnoreCase(o.status()))
                    .toList();

            if (trimmed.toLowerCase().startsWith("/estado") || trimmed.toLowerCase().startsWith("/deudas")) {
                intent = "CONSULTA_SALDO";
                reply = formatObligationsSummary(debtor.fullName(), active);
            } else if (trimmed.toLowerCase().startsWith("/pagar") || trimmed.toLowerCase().startsWith("/confirmar")) {
                intent = "CONFIRMA_PAGO";
                Long targetId = parseFirstLongAfterCommand(trimmed, active);
                if (targetId == null) {
                    reply = "No tienes obligaciones activas pendientes o debes especificar el ID: /pagar ID";
                } else if (backendClients.markObligationPaid(targetId)) {
                    relatedObligationId = targetId;
                    reply = "¡Gracias " + debtor.fullName() + "! Registramos el pago de la obligación #" + targetId + ".";
                } else {
                    reply = "No se pudo actualizar la obligación #" + targetId + ". Verifica el ID con /estado.";
                }
            } else if (trimmed.toLowerCase().startsWith("/prorroga")) {
                intent = "SOLICITA_PRORROGA";
                String[] parts = trimmed.split("\\s+");
                Long targetId = parts.length >= 2 ? tryParseLong(parts[1]) : (active.size() == 1 ? active.get(0).id() : null);
                int days = parts.length >= 3 ? safeInt(parts[2], 3) : 3;
                if (targetId == null) {
                    reply = "Indica el ID de la obligación y los días. Ejemplo: /prorroga 4 5";
                } else {
                    Optional<ObligationDto> extended = backendClients.extendObligation(targetId, days, "Solicitud vía Telegram");
                    if (extended.isPresent()) {
                        relatedObligationId = targetId;
                        reply = "Prórroga aprobada por " + days + " día(s) para la obligación #" + targetId +
                                ". Nueva fecha de vencimiento: " + extended.get().dueDate();
                    } else {
                        reply = "No fue posible prorrogar la obligación #" + targetId + ".";
                    }
                }
            } else {
                String summary = active.isEmpty()
                        ? "Sin obligaciones pendientes"
                        : active.stream()
                        .map(o -> "#" + o.id() + " " + o.concept() + " (" + o.currency() + " " + o.amount() + ", vence " + o.dueDate() + ", " + o.status() + ")")
                        .collect(Collectors.joining("; "));

                AiReplyResult aiResult = backendClients.analyzeReply(debtor.id(), debtor.fullName(), trimmed, summary);
                intent = aiResult.intent();
                relatedObligationId = aiResult.mentionedObligationId();
                if (relatedObligationId == null && active.size() == 1) {
                    relatedObligationId = active.get(0).id();
                }

                if ("CONFIRMA_PAGO".equals(intent) && relatedObligationId != null) {
                    backendClients.markObligationPaid(relatedObligationId);
                } else if ("SOLICITA_PRORROGA".equals(intent) && relatedObligationId != null) {
                    int days = aiResult.requestedExtensionDays() != null ? aiResult.requestedExtensionDays() : 3;
                    backendClients.extendObligation(relatedObligationId, days, "Solicitud por chat Telegram");
                }

                if ("CONSULTA_SALDO".equals(intent)) {
                    reply = aiResult.suggestedReply() + "\n\n" + formatObligationsSummary(debtor.fullName(), active);
                } else {
                    reply = aiResult.suggestedReply();
                }
            }
        }

        DebtorDto resolvedDebtor = debtorOpt.orElse(null);
        backendClients.logTracking(
                resolvedDebtor != null ? resolvedDebtor.id() : null,
                resolvedDebtor != null ? resolvedDebtor.fullName() : (username != null ? "@" + username : "Chat " + chatId),
                relatedObligationId,
                chatId,
                "INBOUND",
                "RECEIVED",
                trimmed,
                null,
                false,
                intent,
                null
        );

        Long sentMsgId = null;
        String deliveryStatus = "SIMULATED";
        String sendError = null;
        if (!simulationMode || botApiClient.isConfigured()) {
            TelegramSendResult sendResult = botApiClient.sendMessage(chatId, reply);
            if (sendResult.success()) {
                deliveryStatus = "SENT";
                sentMsgId = sendResult.messageId();
            } else {
                deliveryStatus = simulationMode ? "SIMULATED" : "FAILED";
                sendError = simulationMode ? null : sendResult.error();
            }
        }

        saveMessageRecord(chatId, username, "OUTBOUND", deliveryStatus, reply, sentMsgId, sendError);
        backendClients.logTracking(
                resolvedDebtor != null ? resolvedDebtor.id() : null,
                resolvedDebtor != null ? resolvedDebtor.fullName() : null,
                relatedObligationId,
                chatId,
                "OUTBOUND",
                "FAILED".equals(deliveryStatus) ? "FAILED" : "SENT",
                reply,
                sendError,
                !"COMANDO".equals(intent),
                intent,
                sentMsgId
        );

        return new SimulateIncomingResponse(chatId, trimmed, reply, intent);
    }

    private String formatObligationsSummary(String debtorName, List<ObligationDto> active) {
        if (active.isEmpty()) {
            return "¡Excelente " + debtorName + "! No tienes obligaciones pendientes en este momento.";
        }
        StringBuilder sb = new StringBuilder("Resumen de obligaciones activas de ").append(debtorName).append(":\n");
        for (ObligationDto o : active) {
            sb.append("- #").append(o.id())
                    .append(" | ").append(o.concept())
                    .append(" | ").append(o.currency()).append(" ").append(o.amount())
                    .append(" | Vence: ").append(o.dueDate())
                    .append(" [").append(o.status()).append("]\n");
        }
        sb.append("\nResponde 'YA PAGUE' o usa /pagar ID o /prorroga ID DIAS.");
        return sb.toString();
    }

    private Long parseFirstLongAfterCommand(String text, List<ObligationDto> active) {
        String[] parts = text.split("\\s+");
        if (parts.length >= 2) {
            Long parsed = tryParseLong(parts[1]);
            if (parsed != null) {
                return parsed;
            }
        }
        return active.size() == 1 ? active.get(0).id() : null;
    }

    private Long tryParseLong(String raw) {
        try {
            return Long.parseLong(raw.replace("#", "").trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private int safeInt(String raw, int fallback) {
        try {
            int val = Integer.parseInt(raw.trim());
            return Math.max(1, Math.min(30, val));
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private void saveMessageRecord(String chatId,
                                   String username,
                                   String direction,
                                   String deliveryStatus,
                                   String text,
                                   Long telegramMessageId,
                                   String error) {
        TelegramMessageRecord record = new TelegramMessageRecord();
        record.setChatId(chatId);
        record.setUsername(username);
        record.setDirection(direction);
        record.setDeliveryStatus(deliveryStatus);
        record.setText(text);
        record.setTelegramMessageId(telegramMessageId);
        record.setErrorMessage(error);
        messageRepository.save(record);
    }
}
