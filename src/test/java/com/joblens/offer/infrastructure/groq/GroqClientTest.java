package com.joblens.offer.infrastructure.groq;

import com.joblens.offer.domain.exception.LlmClientException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.net.SocketTimeoutException;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GroqClientTest {

    private static final String BASE_URL = "https://api.groq.com/openai/v1";
    private static final String CHAT_COMPLETIONS_URL = "https://api.groq.com/openai/v1/chat/completions";
    private static final String API_KEY = "test-api-key";
    // Differs from the model in the properties, so the tests show that the model argument is the one sent.
    private static final String MODEL = "openai/gpt-oss-20b";

    private static final Map<String, Object> SCHEMA = Map.of(
            "type", "object",
            "properties", Map.of("experience", Map.of("type", "string")),
            "required", List.of("experience"),
            "additionalProperties", false);

    private static final String ANSWER = "{\"experience\": \"Semi Senior\"}";

    private final RestClient.Builder restClientBuilder = RestClient.builder().baseUrl(BASE_URL);
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(restClientBuilder).build();
    // Zero default delays, so retries do not really wait.
    private final GroqClient client = clientWithRetryDelays(Duration.ZERO, Duration.ZERO);

    // request

    @Test
    void complete_anyCall_postsToChatCompletionsWithBearerApiKey() {
        server.expect(requestTo(CHAT_COMPLETIONS_URL))
                .andExpect(method(POST))
                .andExpect(header("Authorization", "Bearer " + API_KEY))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andRespond(withSuccess(completion("stop", ANSWER), MediaType.APPLICATION_JSON));

        client.complete(MODEL, "system instruction", "user prompt", SCHEMA);

        server.verify();
    }

    @Test
    void complete_anyCall_sendsModelMessagesStrictSchemaAndReasoningEffort() {
        server.expect(requestTo(CHAT_COMPLETIONS_URL))
                .andExpect(content().json("""
                        {
                          "model": "openai/gpt-oss-20b",
                          "messages": [
                            {"role": "system", "content": "system instruction"},
                            {"role": "user", "content": "user prompt"}
                          ],
                          "response_format": {
                            "type": "json_schema",
                            "json_schema": {
                              "name": "response",
                              "strict": true,
                              "schema": {
                                "type": "object",
                                "properties": {"experience": {"type": "string"}},
                                "required": ["experience"],
                                "additionalProperties": false
                              }
                            }
                          },
                          "reasoning_effort": "low"
                        }
                        """, true))
                .andRespond(withSuccess(completion("stop", ANSWER), MediaType.APPLICATION_JSON));

        client.complete(MODEL, "system instruction", "user prompt", SCHEMA);

        server.verify();
    }

    // response

    @Test
    void complete_finishedAnswer_returnsContentAndIgnoresReasoning() {
        String body = """
                {
                  "id": "chatcmpl-1",
                  "object": "chat.completion",
                  "model": "openai/gpt-oss-120b",
                  "choices": [{
                    "index": 0,
                    "message": {"role": "assistant", "content": "{\\"experience\\": \\"Semi Senior\\"}",
                      "reasoning": "The hint says Semi Senior."},
                    "logprobs": null,
                    "finish_reason": "stop"
                  }],
                  "usage": {"prompt_tokens": 10, "completion_tokens": 5, "total_tokens": 15}
                }
                """;
        server.expect(requestTo(CHAT_COMPLETIONS_URL)).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        String content = client.complete(MODEL, "system instruction", "user prompt", SCHEMA);

        assertThat(content).isEqualTo(ANSWER);
    }

    // rate limit

    @Test
    void complete_tooManyRequestsThenSuccess_returnsContent() {
        server.expect(requestTo(CHAT_COMPLETIONS_URL)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        server.expect(requestTo(CHAT_COMPLETIONS_URL))
                .andRespond(withSuccess(completion("stop", ANSWER), MediaType.APPLICATION_JSON));

        String content = client.complete(MODEL, "system instruction", "user prompt", SCHEMA);

        assertThat(content).isEqualTo(ANSWER);
        server.verify();
    }

    @Test
    void complete_tooManyRequestsOnEveryAttemptWithRetryAfter_throwsLlmClientExceptionAfterThreeAttempts() {
        server.expect(times(3), requestTo(CHAT_COMPLETIONS_URL))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS)
                        .header("retry-after", "0")
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\": {\"message\": \"Rate limit reached\", \"type\": \"tokens\"}}"));

        assertThatThrownBy(() -> client.complete(MODEL, "system instruction", "user prompt", SCHEMA))
                .isInstanceOf(LlmClientException.class)
                .hasMessageContaining("429")
                .hasMessageContaining("retry-after: 0");
        server.verify();
    }

    @Test
    void complete_tooManyRequestsOnEveryAttemptWithoutRetryAfter_throwsLlmClientExceptionAfterThreeAttempts() {
        server.expect(times(3), requestTo(CHAT_COMPLETIONS_URL))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        assertThatThrownBy(() -> client.complete(MODEL, "system instruction", "user prompt", SCHEMA))
                .isInstanceOf(LlmClientException.class)
                .hasMessageContaining("429")
                .hasMessageNotContaining("retry-after");
        server.verify();
    }

    @Test
    void complete_retryAfterWithinMaxRetryDelay_waitsRetryAfterInsteadOfDefaultDelay() {
        // The default delay is above the maximum, so only a Retry-After of 0 lets the call be retried.
        GroqClient client = clientWithRetryDelays(Duration.ofSeconds(31));
        server.expect(requestTo(CHAT_COMPLETIONS_URL))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).header("retry-after", "0"));
        server.expect(requestTo(CHAT_COMPLETIONS_URL))
                .andRespond(withSuccess(completion("stop", ANSWER), MediaType.APPLICATION_JSON));

        String content = client.complete(MODEL, "system instruction", "user prompt", SCHEMA);

        assertThat(content).isEqualTo(ANSWER);
        server.verify();
    }

    @Test
    void complete_retryAfterAboveMaxRetryDelay_throwsLlmClientExceptionWithoutRetrying() {
        server.expect(once(), requestTo(CHAT_COMPLETIONS_URL))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).header("retry-after", "31"));

        assertThatThrownBy(() -> client.complete(MODEL, "system instruction", "user prompt", SCHEMA))
                .isInstanceOf(LlmClientException.class)
                .hasMessageContaining("429")
                .hasMessageContaining("retry-after: 31");
        server.verify();
    }

    // errors

    @Test
    void complete_badRequest_throwsLlmClientExceptionWithoutRetrying() {
        server.expect(once(), requestTo(CHAT_COMPLETIONS_URL)).andRespond(withBadRequest());

        assertThatThrownBy(() -> client.complete(MODEL, "system instruction", "user prompt", SCHEMA))
                .isInstanceOf(LlmClientException.class)
                .hasMessageContaining("400");
        server.verify();
    }

    @Test
    void complete_unauthorized_throwsLlmClientExceptionWithStatus() {
        server.expect(requestTo(CHAT_COMPLETIONS_URL))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\": {\"message\": \"Invalid API Key\", \"type\": \"invalid_request_error\"}}"));

        assertThatThrownBy(() -> client.complete(MODEL, "system instruction", "user prompt", SCHEMA))
                .isInstanceOf(LlmClientException.class)
                .hasMessageContaining("401");
    }

    @Test
    void complete_serverError_throwsLlmClientExceptionWithoutRetrying() {
        server.expect(once(), requestTo(CHAT_COMPLETIONS_URL)).andRespond(withServerError());

        assertThatThrownBy(() -> client.complete(MODEL, "system instruction", "user prompt", SCHEMA))
                .isInstanceOf(LlmClientException.class)
                .hasMessageContaining("500");
        server.verify();
    }

    @Test
    void complete_timeout_throwsLlmClientExceptionWithResourceAccessCause() {
        server.expect(requestTo(CHAT_COMPLETIONS_URL)).andRespond(request -> {
            throw new SocketTimeoutException("Read timed out");
        });

        assertThatThrownBy(() -> client.complete(MODEL, "system instruction", "user prompt", SCHEMA))
                .isInstanceOf(LlmClientException.class)
                .hasCauseInstanceOf(ResourceAccessException.class);
    }

    @Test
    void complete_emptyBody_throwsLlmClientException() {
        server.expect(requestTo(CHAT_COMPLETIONS_URL)).andRespond(withSuccess());

        assertThatThrownBy(() -> client.complete(MODEL, "system instruction", "user prompt", SCHEMA))
                .isInstanceOf(LlmClientException.class)
                .hasMessage("Groq returned an empty body");
    }

    @Test
    void complete_truncatedJsonBody_throwsLlmClientExceptionWithUnreadableCause() {
        String fullBody = completion("stop", ANSWER);
        String truncatedBody = fullBody.substring(0, fullBody.indexOf("finish_reason"));
        server.expect(requestTo(CHAT_COMPLETIONS_URL)).andRespond(withSuccess(truncatedBody, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.complete(MODEL, "system instruction", "user prompt", SCHEMA))
                .isInstanceOf(LlmClientException.class)
                .cause()
                .hasCauseInstanceOf(HttpMessageNotReadableException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"choices\": []}", "{\"id\": \"chatcmpl-1\"}"})
    void complete_noChoices_throwsLlmClientException(String body) {
        server.expect(requestTo(CHAT_COMPLETIONS_URL)).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.complete(MODEL, "system instruction", "user prompt", SCHEMA))
                .isInstanceOf(LlmClientException.class)
                .hasMessage("Groq returned no choices");
    }

    @Test
    void complete_finishReasonLength_throwsLlmClientException() {
        server.expect(requestTo(CHAT_COMPLETIONS_URL))
                .andRespond(withSuccess(completion("length", "{\"experience\": \"Semi"), MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.complete(MODEL, "system instruction", "user prompt", SCHEMA))
                .isInstanceOf(LlmClientException.class)
                .hasMessageContaining("finish_reason: length");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"choices\": [{\"message\": {\"role\": \"assistant\", \"content\": \"\"}, \"finish_reason\": \"stop\"}]}",
            "{\"choices\": [{\"message\": {\"role\": \"assistant\", \"content\": \"  \"}, \"finish_reason\": \"stop\"}]}",
            "{\"choices\": [{\"message\": {\"role\": \"assistant\", \"content\": null}, \"finish_reason\": \"stop\"}]}",
            "{\"choices\": [{\"finish_reason\": \"stop\"}]}"
    })
    void complete_emptyContent_throwsLlmClientException(String body) {
        server.expect(requestTo(CHAT_COMPLETIONS_URL)).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.complete(MODEL, "system instruction", "user prompt", SCHEMA))
                .isInstanceOf(LlmClientException.class)
                .hasMessage("Groq returned empty content");
    }

    private GroqClient clientWithRetryDelays(Duration... retryDelays) {
        return new GroqClient(restClientBuilder.build(), new GroqProperties(
                URI.create(BASE_URL), "openai/gpt-oss-120b", "openai/gpt-oss-120b", API_KEY, "low",
                Duration.ofSeconds(30), 3, List.of(retryDelays), Duration.ofSeconds(30)));
    }

    private static String completion(String finishReason, String content) {
        return """
                {"choices": [{"index": 0, "message": {"role": "assistant", "content": %s}, "finish_reason": "%s"}]}
                """.formatted(quote(content), finishReason);
    }

    private static String quote(String text) {
        return "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }
}
