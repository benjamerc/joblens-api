package com.joblens.offer.infrastructure.getonboard;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class CountryCodeResolverTest {

    @ParameterizedTest
    @MethodSource("locationsWithCountry")
    void resolve_locationWithCountry_returnsLowercaseCode(String location, String expectedCode) {
        assertThat(CountryCodeResolver.resolve(location)).contains(expectedCode);
    }

    private static Stream<Arguments> locationsWithCountry() {
        return Stream.of(
                Arguments.of("Buenos Aires, Argentina", "ar"),
                Arguments.of(" méxico ", "mx"),
                Arguments.of("CDMX, Mexico", "mx"),
                Arguments.of("Madrid, España", "es"),
                Arguments.of("Santiago, Chile, ", "cl"),
                Arguments.of("New York, United States", "us"),
                Arguments.of("Estados Unidos", "us"),
                Arguments.of("Perú", "pe"),
                Arguments.of("Brasil", "br"),
                Arguments.of("Brazil", "br"),
                Arguments.of("Argentina, Córdoba", "ar"),
                Arguments.of("ARGENTINA", "ar"),
                // "Granada" alone is Grenada's Spanish name; the last part, España, is checked first.
                Arguments.of("Granada, España", "es")
        );
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"Córdoba", "Santiago", "   "})
    void resolve_noCountryInLocation_returnsEmpty(String location) {
        assertThat(CountryCodeResolver.resolve(location)).isEmpty();
    }
}
