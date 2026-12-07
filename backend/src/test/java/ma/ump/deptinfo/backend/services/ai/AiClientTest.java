package ma.ump.deptinfo.backend.services.ai;

import ma.ump.deptinfo.backend.exceptions.AiServiceUnavailableException;
import ma.ump.deptinfo.backend.exceptions.BadRequestException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class AiClientTest {

    private static final String GROQ_URL = "https://api.groq.com/openai/v1/chat/completions";

    @Test
    @DisplayName("isConfigured : false si clé absente sur API distante, true pour Ollama local")
    void isConfigured_checksKeyOrLocalHost() {
        RestClient dummy = RestClient.builder().build();
        AiClient missingKey = new AiClient(GROQ_URL, "  ", "llama-3.3-70b-versatile", dummy);
        AiClient withKey = new AiClient(GROQ_URL, "gsk_test_123", "llama-3.3-70b-versatile", dummy);
        AiClient localOllama = new AiClient("http://localhost:11434/v1/chat/completions", "", "llama3.1", dummy);

        assertFalse(missingKey.isConfigured());
        assertTrue(withKey.isConfigured());
        assertTrue(localOllama.isConfigured());
        assertThrows(AiServiceUnavailableException.class, () -> missingKey.complete("sys", "bonjour"));
    }

    @Test
    @DisplayName("complete : valide l'entrée et renvoie le texte de l'assistant")
    void complete_returnsAssistantReply() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        AiClient client = new AiClient(GROQ_URL, "gsk_test_123", "llama-3.3-70b-versatile", builder.build());

        assertThrows(BadRequestException.class, () -> client.complete("sys", "  "));

        server.expect(requestTo(GROQ_URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer gsk_test_123"))
                .andExpect(content().string(containsString("llama-3.3-70b-versatile")))
                .andRespond(withSuccess("""
                        {
                          "model": "llama-3.3-70b-versatile",
                          "choices": [
                            { "message": { "role": "assistant", "content": "Bonjour ! Voici votre synthèse." } }
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        String answer = client.complete("Tu es l'assistant PGDI.", "Résume mon statut.");

        assertEquals("Bonjour ! Voici votre synthèse.", answer);
        server.verify();
    }

    @Test
    @DisplayName("chat : extrait proprement les tool_calls et leurs arguments JSON")
    void chat_parsesToolCalls() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        AiClient client = new AiClient("http://localhost:11434/v1/chat/completions", "", "llama3.1", builder.build());

        server.expect(requestTo("http://localhost:11434/v1/chat/completions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().string(containsString("get_student_grades")))
                .andRespond(withSuccess("""
                        {
                          "model": "llama3.1",
                          "choices": [
                            {
                              "message": {
                                "role": "assistant",
                                "content": null,
                                "tool_calls": [
                                  {
                                    "id": "call_abc1",
                                    "type": "function",
                                    "function": {
                                      "name": "get_student_grades",
                                      "arguments": "{\\"semester\\":\\"S3\\",\\"limit\\":5}"
                                    }
                                  }
                                ]
                              }
                            }
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        AiToolDefinition tool = new AiToolDefinition(
                "get_student_grades",
                "Lit les notes de l'étudiant connecté",
                Map.of("type", "object", "properties", Map.of("semester", Map.of("type", "string"))));

        AiChatResult result = client.chat(List.of(AiMessage.user("Donne mes notes S3")), List.of(tool));

        assertTrue(result.hasToolCalls());
        assertEquals(1, result.toolCalls().size());
        AiToolCall call = result.toolCalls().get(0);
        assertEquals("call_abc1", call.id());
        assertEquals("get_student_grades", call.name());
        assertEquals("S3", call.arguments().get("semester"));
        assertEquals(5, ((Number) call.arguments().get("limit")).intValue());
        server.verify();
    }

    @Test
    @DisplayName("chat : mappe un HTTP 429 ou 500 du fournisseur vers 503 AiServiceUnavailableException")
    void chat_upstreamErrorThrowsServiceUnavailable() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        AiClient client = new AiClient(GROQ_URL, "gsk_test_123", "llama-3.3-70b-versatile", builder.build());

        server.expect(requestTo(GROQ_URL))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        AiServiceUnavailableException ex = assertThrows(AiServiceUnavailableException.class,
                () -> client.complete("sys", "question"));
        assertTrue(ex.getMessage().contains("Quota"));
        server.verify();
    }
}
