package ma.ump.deptinfo.backend.services.ai;

import ma.ump.deptinfo.backend.exceptions.AiServiceUnavailableException;
import ma.ump.deptinfo.backend.exceptions.BadRequestException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.json.JsonParser;
import org.springframework.boot.json.JsonParserFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * PGDI2026-103 : client HTTP partagé compatible OpenAI Chat Completions (Groq par défaut,
 * Ollama local ou OpenAI via variables d'environnement AI_API_URL / AI_API_KEY / AI_MODEL).
 * Utilisable en mode texte simple ({@link #complete}) ou en boucle Tool Calling ({@link #chat}).
 */
@Service
public class AiClient {

    private static final Logger log = LoggerFactory.getLogger(AiClient.class);
    private static final Set<String> LOCAL_HOSTS = Set.of("localhost", "127.0.0.1", "::1", "host.docker.internal", "ollama");
    private static final JsonParser JSON = JsonParserFactory.getJsonParser();

    private final String apiUrl;
    private final String apiKey;
    private final String model;
    private final RestClient http;

    @Autowired
    public AiClient(@Value("${app.ai.api-url:https://api.groq.com/openai/v1/chat/completions}") String apiUrl,
                    @Value("${app.ai.api-key:}") String apiKey,
                    @Value("${app.ai.model:llama-3.3-70b-versatile}") String model,
                    @Value("${app.ai.timeout-seconds:25}") int timeoutSeconds) {
        this(apiUrl, apiKey, model, buildRestClient(timeoutSeconds));
    }

    AiClient(String apiUrl, String apiKey, String model, RestClient http) {
        this.apiUrl = apiUrl == null ? "" : apiUrl.trim();
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = model == null || model.isBlank() ? "llama-3.3-70b-versatile" : model.trim();
        this.http = http;
    }

    private static RestClient buildRestClient(int timeoutSeconds) {
        int seconds = Math.max(5, timeoutSeconds);
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(seconds));
        factory.setReadTimeout(Duration.ofSeconds(seconds));
        return RestClient.builder().requestFactory(factory).build();
    }

    /** Vrai si une clé est fournie ou si l'URL pointe vers un serveur Ollama local sans clé. */
    public boolean isConfigured() {
        return !apiUrl.isEmpty() && (!apiKey.isEmpty() || isLocalEndpoint(apiUrl));
    }

    public String getModel() {
        return model;
    }

    /** Appel simple « prompt système + question » sans outils (ex. résumés, recommandations, brouillons). */
    public String complete(String systemPrompt, String userPrompt) {
        if (userPrompt == null || userPrompt.isBlank()) {
            throw new BadRequestException("Le message envoyé à l'assistant IA ne peut pas être vide.");
        }
        List<AiMessage> messages = new ArrayList<>();
        if (systemPrompt != null && !systemPrompt.isBlank()) {
            messages.add(AiMessage.system(systemPrompt.trim()));
        }
        messages.add(AiMessage.user(userPrompt.trim()));
        AiChatResult result = chat(messages, List.of());
        return result.content() == null ? "" : result.content();
    }

    /** Appel complet supportant l'historique multi-tours et le Tool Calling OpenAI/Groq. */
    public AiChatResult chat(List<AiMessage> messages, List<AiToolDefinition> tools) {
        if (!isConfigured()) {
            throw new AiServiceUnavailableException(
                    "Service IA non configuré : renseignez AI_API_KEY dans .env (Groq) ou utilisez Ollama local.");
        }
        if (messages == null || messages.isEmpty()) {
            throw new BadRequestException("La conversation IA doit contenir au moins un message.");
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("temperature", 0.2);
        body.put("messages", messages.stream().map(AiMessage::toPayload).toList());
        if (tools != null && !tools.isEmpty()) {
            body.put("tools", tools.stream().map(AiToolDefinition::toPayload).toList());
            body.put("tool_choice", "auto");
        }

        try {
            RestClient.RequestBodySpec request = http.post()
                    .uri(apiUrl)
                    .contentType(MediaType.APPLICATION_JSON);
            if (!apiKey.isEmpty()) {
                request.header("Authorization", "Bearer " + apiKey);
            }
            Map<String, Object> response = request
                    .body(body)
                    .retrieve()
                    .body(new ParameterizedTypeReference<Map<String, Object>>() { });
            return parseResponse(response);
        } catch (RestClientResponseException ex) {
            log.warn("Erreur HTTP fournisseur IA ({}): {}", ex.getStatusCode().value(), ex.getStatusText());
            String detail = ex.getStatusCode().value() == 429
                    ? "Quota temporaire du service IA atteint, réessayez dans quelques secondes."
                    : "Le service IA a renvoyé une erreur (" + ex.getStatusCode().value() + ").";
            throw new AiServiceUnavailableException(detail, ex);
        } catch (RestClientException ex) {
            log.warn("Fournisseur IA inaccessible ({}): {}", apiUrl, ex.getMessage());
            throw new AiServiceUnavailableException("Service IA temporairement indisponible.", ex);
        }
    }

    private AiChatResult parseResponse(Map<String, Object> response) {
        if (response == null || !(response.get("choices") instanceof List<?> choices) || choices.isEmpty()) {
            throw new AiServiceUnavailableException("Réponse vide reçue du service IA.");
        }
        if (!(choices.get(0) instanceof Map<?, ?> choice) || !(choice.get("message") instanceof Map<?, ?> message)) {
            throw new AiServiceUnavailableException("Format de réponse IA inattendu.");
        }

        Object contentObj = message.get("content");
        String content = contentObj == null ? null : String.valueOf(contentObj).trim();
        String usedModel = response.get("model") == null ? model : String.valueOf(response.get("model"));
        List<AiToolCall> calls = parseToolCalls(message.get("tool_calls"));
        return new AiChatResult(content, calls, usedModel);
    }

    private static List<AiToolCall> parseToolCalls(Object rawCalls) {
        if (!(rawCalls instanceof List<?> list) || list.isEmpty()) {
            return List.of();
        }
        List<AiToolCall> result = new ArrayList<>();
        for (Object item : list) {
            if (!(item instanceof Map<?, ?> callMap)) continue;
            if (!(callMap.get("function") instanceof Map<?, ?> fnMap)) continue;
            String id = callMap.get("id") == null ? "" : String.valueOf(callMap.get("id"));
            String name = fnMap.get("name") == null ? "" : String.valueOf(fnMap.get("name"));
            if (name.isBlank()) continue;
            String rawArgs = fnMap.get("arguments") == null ? "{}" : String.valueOf(fnMap.get("arguments"));
            result.add(new AiToolCall(id, name, rawArgs, parseArguments(rawArgs)));
        }
        return result;
    }

    private static Map<String, Object> parseArguments(String rawArgs) {
        if (rawArgs == null || rawArgs.isBlank()) {
            return Map.of();
        }
        try {
            return JSON.parseMap(rawArgs);
        } catch (RuntimeException ex) {
            return Map.of();
        }
    }

    private static boolean isLocalEndpoint(String url) {
        try {
            String host = URI.create(url).getHost();
            return host != null && LOCAL_HOSTS.contains(host.toLowerCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }
}
