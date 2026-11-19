package com.joblens.offer.infrastructure.groq;

import com.joblens.offer.domain.exception.LlmClientException;
import com.joblens.offer.infrastructure.groq.dto.GroqChatRequest;
import com.joblens.offer.infrastructure.groq.dto.GroqChatResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.util.List;
import java.util.Map;

/**
 * Low-level client for Groq's OpenAI-compatible chat completions API. One call, no retries, no caching.
 */
@Component
public class GroqClient {

    private static final String CHAT_COMPLETIONS_PATH = "/chat/completions";
    private static final String SCHEMA_NAME = "response";
    private static final String FINISH_REASON_STOP = "stop";

    private final RestClient restClient;
    private final GroqProperties properties;

    public GroqClient(@Qualifier("groqRestClient") RestClient restClient, GroqProperties properties) {
        this.restClient = restClient;
        this.properties = properties;
    }

    /**
     * Sends the system instruction and the user prompt, and asks for an answer that strictly follows the schema.
     *
     * @param model  Groq model id, for example {@code openai/gpt-oss-120b}
     * @param schema JSON schema of the answer; strict mode needs every property in {@code required} and
     *               {@code additionalProperties: false} on every object
     * @return the JSON text produced by the model ({@code choices[0].message.content})
     * @throws LlmClientException on a non-2xx response, a timeout, an unreadable or empty body, no choices,
     *                            a finish reason other than {@code stop} or empty content
     */
    public String complete(String model, String systemInstruction, String userPrompt, Map<String, Object> schema) {
        GroqChatRequest request = new GroqChatRequest(
                model,
                List.of(new GroqChatRequest.Message("system", systemInstruction),
                        new GroqChatRequest.Message("user", userPrompt)),
                new GroqChatRequest.ResponseFormat("json_schema",
                        new GroqChatRequest.JsonSchema(SCHEMA_NAME, true, schema)),
                properties.reasoningEffort());
        GroqChatResponse response;
        try {
            response = restClient.post()
                    .uri(CHAT_COMPLETIONS_PATH)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.apiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(GroqChatResponse.class);
        } catch (RestClientResponseException e) {
            throw new LlmClientException(describeHttpError(e), e);
        } catch (RestClientException e) {
            throw new LlmClientException("Groq request failed: " + e.getMessage(), e);
        }
        return contentOf(response);
    }

    private String describeHttpError(RestClientResponseException e) {
        StringBuilder message = new StringBuilder("Groq returned HTTP ").append(e.getStatusCode().value());
        String retryAfter = e.getResponseHeaders() == null ? null : e.getResponseHeaders().getFirst(HttpHeaders.RETRY_AFTER);
        if (e.getStatusCode().value() == HttpStatus.TOO_MANY_REQUESTS.value() && retryAfter != null) {
            message.append(" (retry-after: ").append(retryAfter).append(')');
        }
        return message.append(": ").append(e.getResponseBodyAsString()).toString();
    }

    private String contentOf(GroqChatResponse response) {
        if (response == null) {
            throw new LlmClientException("Groq returned an empty body");
        }
        if (response.choices() == null || response.choices().isEmpty()) {
            throw new LlmClientException("Groq returned no choices");
        }
        GroqChatResponse.Choice choice = response.choices().getFirst();
        if (!FINISH_REASON_STOP.equals(choice.finishReason())) {
            throw new LlmClientException("Groq did not finish the answer, finish_reason: " + choice.finishReason());
        }
        String content = choice.message() == null ? null : choice.message().content();
        if (content == null || content.isBlank()) {
            throw new LlmClientException("Groq returned empty content");
        }
        return content;
    }
}
