package com.joblens.offer.infrastructure.groq;

import com.joblens.offer.domain.entity.Offer;
import com.joblens.offer.domain.entity.WorkMode;
import com.joblens.offer.domain.exception.LlmClientException;
import com.joblens.offer.domain.normalization.NormalizationHints;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GroqOfferNormalizerTest {

    private static final NormalizationHints HINTS = new NormalizationHints("Semi Senior", List.of("Chile"), List.of());

    private static final GroqProperties PROPERTIES = new GroqProperties(URI.create("https://api.groq.com/openai/v1"),
            "openai/gpt-oss-120b", "openai/gpt-oss-20b", "test-api-key", "low", Duration.ofSeconds(30), 3,
            List.of(Duration.ZERO, Duration.ZERO), Duration.ofSeconds(30));

    private final GroqClient groqClient = mock(GroqClient.class);
    private final GroqOfferNormalizer normalizer =
            new GroqOfferNormalizer(groqClient, PROPERTIES, JsonMapper.builder().build());

    @Test
    void normalize_validAnswer_completesOffer() {
        Offer offer = offer();
        answer("{\"experience\": \"Semi Senior (3+ años)\", \"location\": \"Santiago, Chile\"}");

        normalizer.normalize(offer, HINTS);

        assertThat(offer.getExperience()).isEqualTo("Semi Senior (3+ años)");
        assertThat(offer.getLocation()).isEqualTo("Santiago, Chile");
    }

    @Test
    void normalize_valuesAtColumnLimits_completesOffer() {
        Offer offer = offer();
        String experience = "a".repeat(100);
        String location = "b".repeat(255);
        answer("{\"experience\": \"%s\", \"location\": \"%s\"}".formatted(experience, location));

        normalizer.normalize(offer, HINTS);

        assertThat(offer.getExperience()).isEqualTo(experience);
        assertThat(offer.getLocation()).isEqualTo(location);
    }

    static Stream<Arguments> nullAnswers() {
        return Stream.of(
                Arguments.of("{\"experience\": null, \"location\": null}", null, null),
                Arguments.of("{\"experience\": null, \"location\": \"Chile\"}", null, "Chile"),
                Arguments.of("{\"experience\": \"Semi Senior\", \"location\": null}", "Semi Senior", null));
    }

    @ParameterizedTest
    @MethodSource("nullAnswers")
    void normalize_nullValue_completesOfferWithNull(String json, String expectedExperience, String expectedLocation) {
        // Starts with values, so a null in the result shows the answer was written, not skipped.
        Offer offer = new Offer("Desarrollador Java", "Buscamos un desarrollador Java.",
                "https://www.getonbrd.com/jobs/java", "Java", "Junior", "Perú", WorkMode.REMOTE, "Get on Board",
                "SONDA", Instant.parse("2026-11-06T19:29:36Z"));
        answer(json);

        normalizer.normalize(offer, HINTS);

        assertThat(offer.getExperience()).isEqualTo(expectedExperience);
        assertThat(offer.getLocation()).isEqualTo(expectedLocation);
    }

    // request

    @Test
    void normalize_anyOffer_sendsModelSystemInstructionAndStrictSchema() {
        answer("{\"experience\": \"Semi Senior\", \"location\": \"Chile\"}");

        normalizer.normalize(offer(), HINTS);

        verify(groqClient).complete(eq("openai/gpt-oss-120b"), eq(GroqOfferNormalizer.SYSTEM_INSTRUCTION),
                anyString(), eq(Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "experience", Map.of("type", List.of("string", "null")),
                                "location", Map.of("type", List.of("string", "null"))),
                        "required", List.of("experience", "location"),
                        "additionalProperties", false)));
    }

    @Test
    void normalize_offerAndHints_sendsThemInUserPrompt() {
        answer("{\"experience\": \"Semi Senior\", \"location\": \"Chile\"}");

        normalizer.normalize(offer(), new NormalizationHints("Semi Senior", List.of("Chile", "Argentina"),
                List.of("South America", "Central America")));

        assertThat(sentPrompt()).isEqualTo("""
                Hints:
                - Seniority: Semi Senior
                - Countries: Chile, Argentina
                - Regions: South America, Central America

                <offer>
                Title: Desarrollador Java
                Work mode: HYBRID
                Technologies: Java, Spring Boot
                Description:
                Buscamos un desarrollador Java en Santiago.
                Experiencia de 3 años.
                </offer>
                """);
    }

    @Test
    void normalize_hintsWithoutSeniorityCountriesOrRegions_sendsNone() {
        answer("{\"experience\": null, \"location\": null}");

        normalizer.normalize(offer(), new NormalizationHints(null, null, null));

        assertThat(sentPrompt()).contains("- Seniority: (none)\n- Countries: (none)\n- Regions: (none)\n");
    }

    @Test
    void normalize_blankOfferFieldsAndHints_sendsNone() {
        answer("{\"experience\": null, \"location\": null}");
        Offer offer = new Offer("Desarrollador Java", "   ", "https://www.getonbrd.com/jobs/java", "", null, null,
                WorkMode.HYBRID, "Get on Board", "SONDA", Instant.parse("2026-11-06T19:29:36Z"));

        normalizer.normalize(offer, new NormalizationHints("  ", List.of(" "), List.of(" ")));

        assertThat(sentPrompt()).isEqualTo("""
                Hints:
                - Seniority: (none)
                - Countries: (none)
                - Regions: (none)

                <offer>
                Title: Desarrollador Java
                Work mode: HYBRID
                Technologies: (none)
                Description:
                (none)
                </offer>
                """);
    }

    @Test
    void normalize_descriptionLongerThanCap_sendsItTruncatedAndLeavesDescriptionUnchanged() {
        answer("{\"experience\": \"Semi Senior\", \"location\": \"Chile\"}");
        String description = "a".repeat(6000) + "b";
        Offer offer = new Offer("Desarrollador Java", description, "https://www.getonbrd.com/jobs/java", "Java",
                null, null, WorkMode.HYBRID, "Get on Board", "SONDA", Instant.parse("2026-11-06T19:29:36Z"));

        normalizer.normalize(offer, HINTS);

        assertThat(sentPrompt()).contains("Description:\n" + "a".repeat(6000) + "[...]\n</offer>")
                .doesNotContain("b\n</offer>");
        assertThat(offer.getDescription()).isEqualTo(description);
    }

    // invalid answers

    @ParameterizedTest
    @ValueSource(strings = {
            "not json",
            "{\"experience\": \"Semi Senior\"",
            "[\"Semi Senior\", \"Chile\"]",
            "null"
    })
    void normalize_invalidJson_throwsAndLeavesOfferUnchanged(String json) {
        assertThrowsAndLeavesOfferUnchanged(json);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"location\": \"Chile\"}",
            "{\"experience\": \"Semi Senior\"}",
            "{\"experience\": null}"
    })
    void normalize_missingField_throwsAndLeavesOfferUnchanged(String json) {
        assertThrowsAndLeavesOfferUnchanged(json);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"experience\": \"\", \"location\": \"Chile\"}",
            "{\"experience\": \"Semi Senior\", \"location\": \"   \"}",
            "{\"experience\": \"   \", \"location\": null}",
            "{\"experience\": null, \"location\": \"\"}"
    })
    void normalize_blankValue_throwsAndLeavesOfferUnchanged(String json) {
        assertThrowsAndLeavesOfferUnchanged(json);
    }

    @Test
    void normalize_experienceLongerThan100_throwsAndLeavesOfferUnchanged() {
        assertThrowsAndLeavesOfferUnchanged(
                "{\"experience\": \"%s\", \"location\": \"Chile\"}".formatted("a".repeat(101)));
    }

    @Test
    void normalize_locationLongerThan255_throwsAndLeavesOfferUnchanged() {
        assertThrowsAndLeavesOfferUnchanged(
                "{\"experience\": \"Semi Senior\", \"location\": \"%s\"}".formatted("b".repeat(256)));
    }

    @Test
    void normalize_clientFails_propagatesExceptionAndLeavesOfferUnchanged() {
        Offer offer = offer();
        when(groqClient.complete(anyString(), anyString(), anyString(), any()))
                .thenThrow(new LlmClientException("Groq returned HTTP 500"));

        assertThatThrownBy(() -> normalizer.normalize(offer, HINTS))
                .isInstanceOf(LlmClientException.class)
                .hasMessage("Groq returned HTTP 500");
        assertThat(offer.getExperience()).isNull();
        assertThat(offer.getLocation()).isNull();
    }

    private void assertThrowsAndLeavesOfferUnchanged(String json) {
        Offer offer = offer();
        answer(json);

        assertThatThrownBy(() -> normalizer.normalize(offer, HINTS)).isInstanceOf(LlmClientException.class);
        assertThat(offer.getExperience()).isNull();
        assertThat(offer.getLocation()).isNull();
    }

    private void answer(String json) {
        when(groqClient.complete(anyString(), anyString(), anyString(), any())).thenReturn(json);
    }

    private String sentPrompt() {
        ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
        verify(groqClient).complete(anyString(), anyString(), prompt.capture(), any());
        return prompt.getValue();
    }

    private static Offer offer() {
        return new Offer("Desarrollador Java", "Buscamos un desarrollador Java en Santiago.\nExperiencia de 3 años.",
                "https://www.getonbrd.com/jobs/desarrollador-java-sonda-santiago", "Java, Spring Boot", null, null,
                WorkMode.HYBRID, "Get on Board", "SONDA", Instant.parse("2026-11-06T19:29:36Z"));
    }
}
