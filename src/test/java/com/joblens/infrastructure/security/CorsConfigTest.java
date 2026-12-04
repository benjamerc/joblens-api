package com.joblens.infrastructure.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.cors.CorsConfiguration;

import static org.assertj.core.api.Assertions.assertThat;

class CorsConfigTest {

    private static final String API_BASE_PATH = "/api/v1";

    private final CorsConfig corsConfig = new CorsConfig();

    @Test
    void corsConfigurationSource_originsWithSpacesAndEmptyItems_keepsTrimmedOrigins() {
        CorsConfiguration configuration =
                configurationFor(" https://a.example , ,https://b.example,", API_BASE_PATH + "/auth/login");

        assertThat(configuration.getAllowedOrigins()).containsExactly("https://a.example", "https://b.example");
    }

    @Test
    void corsConfigurationSource_blankOrigins_allowsNoOrigin() {
        CorsConfiguration configuration = configurationFor(" , ", API_BASE_PATH + "/auth/login");

        assertThat(configuration.getAllowedOrigins()).isEmpty();
        assertThat(configuration.checkOrigin("https://a.example")).isNull();
    }

    @Test
    void corsConfigurationSource_pathOutsideApiBasePath_hasNoConfiguration() {
        assertThat(configurationFor("https://a.example", "/error")).isNull();
    }

    private CorsConfiguration configurationFor(String allowedOrigins, String path) {
        return corsConfig.corsConfigurationSource(API_BASE_PATH, allowedOrigins)
                .getCorsConfiguration(new MockHttpServletRequest("GET", path));
    }
}
