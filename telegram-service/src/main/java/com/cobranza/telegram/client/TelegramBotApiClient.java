package com.cobranza.telegram.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Component
public class TelegramBotApiClient {

    private static final Logger log = LoggerFactory.getLogger(TelegramBotApiClient.class);

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String token;
    private final String username;
    private final boolean pollingEnabled;

    public TelegramBotApiClient(ObjectMapper objectMapper,
                                @Value("${telegram.bot.token:}") String token,
                                @Value("${telegram.bot.username:}") String username,
                                @Value("${telegram.bot.polling-enabled:true}") boolean pollingEnabled,
                                @Value("${telegram.bot.api-base-url:https://api.telegram.org}") String apiBaseUrl) {
        this.objectMapper = objectMapper;
        this.token = token != null ? token.trim() : "";
        this.username = username != null ? username.trim() : "";
        this.pollingEnabled = pollingEnabled;
        this.restClient = RestClient.builder()
                .baseUrl(apiBaseUrl)
                .build();
    }

    public boolean isConfigured() {
        return !token.isBlank();
    }

    public boolean isPollingEnabled() {
        return pollingEnabled;
    }

    public String getUsername() {
        return username;
    }

    public TelegramSendResult sendMessage(String chatId, String text) {
        if (!isConfigured()) {
            return new TelegramSendResult(false, null, "TELEGRAM_BOT_TOKEN no configurado");
        }
        try {
            String response = restClient.post()
                    .uri("/bot{token}/sendMessage", token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of(
                            "chat_id", chatId,
                            "text", text
                    ))
                    .retrieve()
                    .body(String.class);

            JsonNode root = objectMapper.readTree(response);
            if (root.path("ok").asBoolean(false)) {
                long msgId = root.path("result").path("message_id").asLong();
                return new TelegramSendResult(true, msgId, null);
            }
            return new TelegramSendResult(false, null, root.path("description").asText("Error desconocido de Telegram"));
        } catch (Exception ex) {
            log.warn("Error enviando mensaje Telegram a chatId={}: {}", chatId, ex.getMessage());
            return new TelegramSendResult(false, null, ex.getMessage());
        }
    }

    public List<TelegramUpdate> getUpdates(long offset) {
        if (!isConfigured()) {
            return List.of();
        }
        try {
            String response = restClient.get()
                    .uri("/bot{token}/getUpdates?offset={offset}&timeout=10", token, offset)
                    .retrieve()
                    .body(String.class);

            JsonNode root = objectMapper.readTree(response);
            if (!root.path("ok").asBoolean(false)) {
                return List.of();
            }
            List<TelegramUpdate> updates = new ArrayList<>();
            for (JsonNode node : root.path("result")) {
                long updateId = node.path("update_id").asLong();
                JsonNode message = node.path("message");
                if (!message.isMissingNode() && message.hasNonNull("text")) {
                    String chatId = message.path("chat").path("id").asText();
                    String uname = message.path("from").path("username").asText("");
                    String text = message.path("text").asText("");
                    updates.add(new TelegramUpdate(updateId, chatId, uname, text));
                } else {
                    updates.add(new TelegramUpdate(updateId, null, null, null));
                }
            }
            return updates;
        } catch (Exception ex) {
            log.debug("No se pudieron consultar updates de Telegram: {}", ex.getMessage());
            return List.of();
        }
    }

    public record TelegramSendResult(boolean success, Long messageId, String error) {
    }

    public record TelegramUpdate(long updateId, String chatId, String username, String text) {
    }
}
