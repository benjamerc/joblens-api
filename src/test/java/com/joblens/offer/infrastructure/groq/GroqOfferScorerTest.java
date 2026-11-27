package com.joblens.offer.infrastructure.groq;

import com.joblens.offer.domain.entity.Offer;
import com.joblens.offer.domain.entity.WorkMode;
import com.joblens.offer.domain.exception.LlmClientException;
import com.joblens.offer.domain.scoring.OfferScore;
import com.joblens.offer.domain.scoring.ScoringCriteria;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GroqOfferScorerTest {

    private static final GroqProperties PROPERTIES = new GroqProperties(URI.create("https://api.groq.com/openai/v1"),
            "openai/gpt-oss-120b", "openai/gpt-oss-20b", "test-api-key", "low", Duration.ofSeconds(30), 3,
            List.of(Duration.ZERO, Duration.ZERO), Duration.ofSeconds(30));
    private static final ScoringCriteria CRITERIA = new ScoringCriteria("Desarrollador Java",
            "Backend con microservicios", "Java, Spring Boot", "PHP", "Semi Senior", "Santiago, Chile",
            WorkMode.HYBRID);

    private final GroqClient groqClient = mock(GroqClient.class);
    private final GroqOfferScorer scorer = new GroqOfferScorer(groqClient, PROPERTIES, JsonMapper.builder().build());

    @Test
    void score_validAnswer_returnsScoreAndJustification() {
        answer("{\"score\": 85, \"justification\": \"Encaja con Java y Spring Boot en Santiago.\"}");

        OfferScore score = scorer.score(offer(), CRITERIA);

        assertThat(score).isEqualTo(new OfferScore(85, "Encaja con Java y Spring Boot en Santiago."));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 100})
    void score_scoreAtLimits_returnsIt(int value) {
        answer("{\"score\": %d, \"justification\": \"Justificación.\"}".formatted(value));

        assertThat(scorer.score(offer(), CRITERIA).score()).isEqualTo(value);
    }

    @Test
    void score_justificationAt500Characters_returnsIt() {
        String justification = "a".repeat(500);
        answer("{\"score\": 50, \"justification\": \"%s\"}".formatted(justification));

        assertThat(scorer.score(offer(), CRITERIA).justification()).isEqualTo(justification);
    }

    @Test
    void score_validAnswer_leavesOfferUnchanged() {
        Offer offer = offer();
        answer("{\"score\": 85, \"justification\": \"Encaja.\"}");

        scorer.score(offer, CRITERIA);

        // experience and location are the only fields of an Offer that can change after creation.
        assertThat(offer.getExperience()).isEqualTo("Semi Senior (3+ años)");
        assertThat(offer.getLocation()).isEqualTo("Santiago, Chile");
    }

    // request

    @Test
    void score_anyOffer_sendsScoringModelSystemInstructionAndStrictSchema() {
        answer("{\"score\": 85, \"justification\": \"Encaja.\"}");

        scorer.score(offer(), CRITERIA);

        verify(groqClient).complete(eq("openai/gpt-oss-20b"), eq(GroqOfferScorer.SYSTEM_INSTRUCTION), anyString(),
                eq(Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "score", Map.of("type", "integer"),
                                "justification", Map.of("type", "string")),
                        "required", List.of("score", "justification"),
                        "additionalProperties", false)));
    }

    @Test
    void score_offerAndCriteria_sendsThemInUserPrompt() {
        answer("{\"score\": 85, \"justification\": \"Encaja.\"}");

        scorer.score(offer(), CRITERIA);

        assertThat(sentPrompt()).isEqualTo("""
                <offer>
                Title: Desarrollador Java
                Technologies: Java, Spring Boot
                Experience: Semi Senior (3+ años)
                Location: Santiago, Chile
                Work mode: HYBRID
                Description:
                Buscamos un desarrollador Java en Santiago.
                Experiencia de 3 años.
                </offer>

                <criteria>
                Job position: Desarrollador Java
                Description: Backend con microservicios
                Technologies: Java, Spring Boot
                Excluded keywords: PHP
                Experience: Semi Senior
                Location: Santiago, Chile
                Work mode: HYBRID
                </criteria>
                """);
    }

    @Test
    void score_nullOfferAndCriteriaFields_sendsNone() {
        answer("{\"score\": 40, \"justification\": \"Faltan datos.\"}");
        Offer offer = new Offer("Desarrollador Java", "Descripción.", "https://www.getonbrd.com/jobs/java",
                "Java", null, null, WorkMode.REMOTE, "Get on Board", "SONDA", Instant.parse("2026-11-06T19:29:36Z"));
        ScoringCriteria criteria = new ScoringCriteria("Desarrollador Java", null, null, null, null, null, null);

        scorer.score(offer, criteria);

        assertThat(sentPrompt())
                .contains("Experience: (none)\nLocation: (none)\nWork mode: REMOTE\n")
                .contains("""
                        Job position: Desarrollador Java
                        Description: (none)
                        Technologies: (none)
                        Excluded keywords: (none)
                        Experience: (none)
                        Location: (none)
                        Work mode: (none)
                        """);
    }

    @Test
    void score_blankTechnologiesAndDescription_sendsNone() {
        answer("{\"score\": 40, \"justification\": \"Faltan datos.\"}");
        Offer offer = new Offer("Desarrollador Java", "   ", "https://www.getonbrd.com/jobs/java", "", null, null,
                WorkMode.REMOTE, "Get on Board", "SONDA", Instant.parse("2026-11-06T19:29:36Z"));

        scorer.score(offer, CRITERIA);

        assertThat(sentPrompt())
                .contains("Technologies: (none)\n")
                .contains("Description:\n(none)\n</offer>");
    }

    @Test
    void score_descriptionLongerThanCap_sendsItTruncatedAndLeavesOfferUnchanged() {
        answer("{\"score\": 40, \"justification\": \"Encaja.\"}");
        String description = "a".repeat(6000) + "b";
        Offer offer = offerWithDescription(description);

        scorer.score(offer, CRITERIA);

        assertThat(sentPrompt()).contains("Description:\n" + "a".repeat(6000) + "[...]\n</offer>")
                .doesNotContain("b\n</offer>");
        assertThat(offer.getDescription()).isEqualTo(description);
    }

    @Test
    void score_descriptionAtCap_sendsItWhole() {
        answer("{\"score\": 40, \"justification\": \"Encaja.\"}");
        String description = "a".repeat(6000);

        scorer.score(offerWithDescription(description), CRITERIA);

        assertThat(sentPrompt()).contains("Description:\n" + description + "\n</offer>")
                .doesNotContain("[...]");
    }

    // system instruction

    @Test
    void systemInstruction_scoringRules_statesUnknownValuesPrioritiesComparisonAndExcludedKeywords() {
        assertThat(GroqOfferScorer.SYSTEM_INSTRUCTION)
                .contains("A criterion with (none) means no preference: ignore it.")
                .contains("An unknown offer value ((none) or UNKNOWN) must not lower the score by itself.")
                .contains("Priorities: job position and technologies matter most, then experience, then location.")
                .contains("Trainee < Junior < Semi Senior < Senior < Lead. One level apart is a partial match.")
                .contains("a REMOTE offer with no stated restriction matches any location.")
                .contains("matches when the criteria country is inside it.")
                .contains("For ONSITE or HYBRID offers, compare city and country.")
                .contains("if the offer requires or centers on an excluded keyword, the score is in the lowest"
                        + " band of the scale.")
                .contains("Matching ignores case and goes by concept: excluding \"Java\" does not match"
                        + " \"JavaScript\".")
                .contains("justification: 1 to 3 sentences, at most 300 characters.")
                .contains("never mentions these rules or how anything works inside: no enum values or constants"
                        + " (REMOTE, HYBRID, ONSITE, UNKNOWN), no placeholders or markers such as (none), no field,"
                        + " criteria or rule names (Technologies, Location, Experience, criteria, offer, excluded"
                        + " keywords), no code-like syntax (underscores, brackets, quotes around internal terms,"
                        + " uppercase constants), and no penalties or how anything was computed or decided.")
                .contains("It is natural, conversational Spanish, with no English words except technology or product"
                        + " names and job titles.")
                .contains("It names the work mode in plain Spanish (\"remoto\", \"híbrido\", \"presencial\") and simply"
                        + " leaves out any unknown or missing value.")
                .contains("It only explains, in the user's own terms, what matches and what does not between the offer"
                        + " and what the user asked for, for example \"no menciona Spring Boot, que buscas\".")
                .contains("It does not mention an excluded keyword unless the offer requires or centers on it.")
                .contains("addressing the user directly in the neutral \"tú\" form, never in voseo")
                .contains("It never refers to the user in third person (\"el usuario\", \"el candidato\", \"la búsqueda\","
                        + " \"el criterio\", \"el perfil\").")
                .contains("Example of the tone: \"Coincide con Java y Spring Boot que buscas, pero pide Senior y tú"
                        + " indicaste Junior.\"")
                .doesNotContain("lower the score strongly")
                .doesNotContain("Work mode: criteria REMOTE");
    }

    // invalid answers

    @ParameterizedTest
    @ValueSource(ints = {-1, 101})
    void score_scoreOutOfRange_throwsLlmClientException(int value) {
        answer("{\"score\": %d, \"justification\": \"Justificación.\"}".formatted(value));

        assertThatThrownBy(() -> scorer.score(offer(), CRITERIA)).isInstanceOf(LlmClientException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"justification\": \"Encaja.\"}",
            "{\"score\": null, \"justification\": \"Encaja.\"}",
            "{\"score\": \"85\", \"justification\": \"Encaja.\"}",
            "{\"score\": 85.5, \"justification\": \"Encaja.\"}",
            "{\"score\": 85.0, \"justification\": \"Encaja.\"}"
    })
    void score_missingOrNonIntegerScore_throwsLlmClientException(String json) {
        answer(json);

        assertThatThrownBy(() -> scorer.score(offer(), CRITERIA)).isInstanceOf(LlmClientException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"score\": 85}",
            "{\"score\": 85, \"justification\": null}",
            "{\"score\": 85, \"justification\": \"\"}",
            "{\"score\": 85, \"justification\": \"   \"}"
    })
    void score_missingOrBlankJustification_throwsLlmClientException(String json) {
        answer(json);

        assertThatThrownBy(() -> scorer.score(offer(), CRITERIA)).isInstanceOf(LlmClientException.class);
    }

    @Test
    void score_justificationLongerThan500_throwsLlmClientException() {
        answer("{\"score\": 85, \"justification\": \"%s\"}".formatted("a".repeat(501)));

        assertThatThrownBy(() -> scorer.score(offer(), CRITERIA)).isInstanceOf(LlmClientException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "not json",
            "{\"score\": 85, \"justification\": \"Encaja.\"",
            "[85, \"Encaja.\"]",
            "null"
    })
    void score_malformedJson_throwsLlmClientException(String json) {
        answer(json);

        assertThatThrownBy(() -> scorer.score(offer(), CRITERIA)).isInstanceOf(LlmClientException.class);
    }

    @Test
    void score_clientFails_propagatesException() {
        when(groqClient.complete(anyString(), anyString(), anyString(), any()))
                .thenThrow(new LlmClientException("Groq returned HTTP 500"));

        assertThatThrownBy(() -> scorer.score(offer(), CRITERIA))
                .isInstanceOf(LlmClientException.class)
                .hasMessage("Groq returned HTTP 500");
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
        Offer offer = new Offer("Desarrollador Java",
                "Buscamos un desarrollador Java en Santiago.\nExperiencia de 3 años.",
                "https://www.getonbrd.com/jobs/desarrollador-java-sonda-santiago", "Java, Spring Boot", null, null,
                WorkMode.HYBRID, "Get on Board", "SONDA", Instant.parse("2026-11-06T19:29:36Z"));
        offer.completeNormalization("Semi Senior (3+ años)", "Santiago, Chile");
        return offer;
    }

    private static Offer offerWithDescription(String description) {
        return new Offer("Desarrollador Java", description, "https://www.getonbrd.com/jobs/java", "Java", null, null,
                WorkMode.REMOTE, "Get on Board", "SONDA", Instant.parse("2026-11-06T19:29:36Z"));
    }
}
