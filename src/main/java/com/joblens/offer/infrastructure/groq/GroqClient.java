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

import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Low-level client for Groq's OpenAI-compatible chat completions API. One call, retried only on HTTP 429, no
 * caching.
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
     * @throws LlmClientException on a non-2xx response (a 429 only once the retries are used up or the wait is
     *                            above {@code max-retry-delay}), a timeout, an unreadable or empty body, no choices,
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
        for (int attempt = 1; ; attempt++) {
            try {
                return contentOf(send(request));
            } catch (RestClientResponseException e) {
                Duration delay = retryDelay(e, attempt);
                if (delay == null) {
                    throw new LlmClientException(describeHttpError(e), e);
                }
                pauseBeforeRetry(delay);
            } catch (RestClientException e) {
                throw new LlmClientException("Groq request failed: " + e.getMessage(), e);
            }
        }
    }

    private GroqChatResponse send(GroqChatRequest request) {
        return restClient.post()
                .uri(CHAT_COMPLETIONS_PATH)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.apiKey())
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(GroqChatResponse.class);
    }

    /**
     * Returns the wait before retrying, or null when the call must fail: not a 429, no attempts left, or a wait
     * above {@code max-retry-delay}.
     */
    private Duration retryDelay(RestClientResponseException e, int attempt) {
        if (e.getStatusCode().value() != HttpStatus.TOO_MANY_REQUESTS.value() || attempt >= properties.maxAttempts()) {
            return null;
        }
        List<Duration> defaults = properties.retryDelays();
        Duration delay = retryAfterOf(e);
        if (delay == null) {
            delay = defaults.get(Math.min(attempt, defaults.size()) - 1);
        }
        return delay.compareTo(properties.maxRetryDelay()) > 0 ? null : delay;
    }

    /**
     * Reads {@code Retry-After} as whole seconds; a missing, negative or non-numeric value (such as an HTTP date)
     * gives null, so the default delay is used.
     */
    private Duration retryAfterOf(RestClientResponseException e) {
        String retryAfter = retryAfterHeader(e);
        if (retryAfter == null) {
            return null;
        }
        try {
            long seconds = Long.parseLong(retryAfter.trim());
            return seconds < 0 ? null : Duration.ofSeconds(seconds);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private void pauseBeforeRetry(Duration delay) {
        try {
            Thread.sleep(delay);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LlmClientException("Interrupted while waiting to retry a Groq request", e);
        }
    }

    private static String retryAfterHeader(RestClientResponseException e) {
        return e.getResponseHeaders() == null ? null : e.getResponseHeaders().getFirst(HttpHeaders.RETRY_AFTER);
    }

    private String describeHttpError(RestClientResponseException e) {
        StringBuilder message = new StringBuilder("Groq returned HTTP ").append(e.getStatusCode().value());
        String retryAfter = retryAfterHeader(e);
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
