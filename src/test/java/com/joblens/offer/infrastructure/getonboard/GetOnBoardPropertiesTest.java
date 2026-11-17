package com.joblens.offer.infrastructure.getonboard;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.net.URI;
import java.time.Duration;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class GetOnBoardPropertiesTest {

    private static final URI BASE_URL = URI.create("https://www.getonbrd.com/api/v0/");
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(15);
    private static final Duration PAGE_DELAY = Duration.ofSeconds(1);

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void validate_validProperties_isValid() {
        assertThat(validator.validate(withPerPage(20))).isEmpty();
    }

    // per page

    @Test
    void validate_perPage120_isValid() {
        assertThat(validator.validate(withPerPage(120))).isEmpty();
    }

    @Test
    void validate_perPage121_returnsPerPageViolation() {
        assertThat(violatedPaths(withPerPage(121))).containsExactly("perPage");
    }

    @Test
    void validate_perPage0_returnsPerPageViolation() {
        assertThat(violatedPaths(withPerPage(0))).containsExactly("perPage");
    }

    // other constraints

    @ParameterizedTest
    @MethodSource("invalidProperties")
    void validate_invalidValue_returnsViolationOnThatProperty(GetOnBoardProperties properties, String expectedPath) {
        assertThat(violatedPaths(properties)).containsExactly(expectedPath);
    }

    private static Stream<Arguments> invalidProperties() {
        return Stream.of(
                Arguments.of(new GetOnBoardProperties(null, CONNECT_TIMEOUT, READ_TIMEOUT, 5, 20, PAGE_DELAY),
                        "baseUrl"),
                Arguments.of(new GetOnBoardProperties(BASE_URL, null, READ_TIMEOUT, 5, 20, PAGE_DELAY),
                        "connectTimeout"),
                Arguments.of(new GetOnBoardProperties(BASE_URL, CONNECT_TIMEOUT, null, 5, 20, PAGE_DELAY),
                        "readTimeout"),
                Arguments.of(new GetOnBoardProperties(BASE_URL, CONNECT_TIMEOUT, READ_TIMEOUT, 0, 20, PAGE_DELAY),
                        "maxPages"),
                Arguments.of(new GetOnBoardProperties(BASE_URL, CONNECT_TIMEOUT, READ_TIMEOUT, 5, 20,
                        Duration.ofMillis(999)), "pageDelay")
        );
    }

    private Stream<String> violatedPaths(GetOnBoardProperties properties) {
        return validator.validate(properties).stream().map(violation -> violation.getPropertyPath().toString());
    }

    private static GetOnBoardProperties withPerPage(int perPage) {
        return new GetOnBoardProperties(BASE_URL, CONNECT_TIMEOUT, READ_TIMEOUT, 5, perPage, PAGE_DELAY);
    }
}
