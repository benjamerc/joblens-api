package com.joblens.offer.infrastructure.groq.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;
import java.util.Map;

/**
 * Body of {@code POST /chat/completions} with a strict JSON schema answer.
 */
public record GroqChatRequest(
        String model,
        List<Message> messages,
        @JsonProperty("response_format") ResponseFormat responseFormat,
        @JsonProperty("reasoning_effort") String reasoningEffort
) {

    public record Message(String role, String content) {
    }

    public record ResponseFormat(
            String type,
            @JsonProperty("json_schema") JsonSchema jsonSchema
    ) {
    }

    public record JsonSchema(String name, boolean strict, Map<String, Object> schema) {
    }
}
