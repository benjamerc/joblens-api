package com.joblens.analysis.domain.service;

import com.joblens.analysis.domain.entity.Analysis;
import com.joblens.analysis.domain.entity.AnalysisResult;
import com.joblens.analysis.web.dto.response.AnalysisResponse;
import com.joblens.analysis.web.dto.response.AnalysisResultResponse;
import com.joblens.configuration.api.ConfigurationReference;
import com.joblens.cv.api.CvReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class AnalysisMapperTest {

    private static final Instant ANALYZED_AT = Instant.parse("2026-02-01T09:00:00Z");
    private static final UUID CONFIGURATION_PUBLIC_ID = UUID.fromString("5d6e7f8a-9b0c-4d1e-8f2a-3b4c5d6e7f8a");
    private static final UUID CV_PUBLIC_ID = UUID.fromString("2a3b4c5d-6e7f-4a8b-9c0d-1e2f3a4b5c6d");

    private final AnalysisMapper analysisMapper = new AnalysisMapperImpl();

    private Analysis analysis;

    @BeforeEach
    void setUp() {
        analysis = new Analysis(7L, 11L, 13L, 17L, new AnalysisResult("Encaja con lo que buscas",
                "Destaca tu experiencia con Spring Boot", "Cinco años con Java", "No muestras Kubernetes",
                "Añade tus proyectos con PostgreSQL"));
        ReflectionTestUtils.setField(analysis, "createdAt", ANALYZED_AT);
    }

    @Test
    void toResponse_analysisConfigurationAndCv_mapsAllFields() {
        AnalysisResponse response = analysisMapper.toResponse(analysis,
                new ConfigurationReference(13L, CONFIGURATION_PUBLIC_ID, "Java Madrid"),
                new CvReference(17L, CV_PUBLIC_ID, "cv-java.pdf"));

        assertThat(response).isEqualTo(new AnalysisResponse(
                CONFIGURATION_PUBLIC_ID,
                "Java Madrid",
                CV_PUBLIC_ID,
                "cv-java.pdf",
                new AnalysisResultResponse("Encaja con lo que buscas", "Destaca tu experiencia con Spring Boot",
                        "Cinco años con Java", "No muestras Kubernetes", "Añade tus proyectos con PostgreSQL"),
                ANALYZED_AT
        ));
    }

    @Test
    void toResponse_nullConfigurationAndCv_leavesTheirFieldsNull() {
        AnalysisResponse response = analysisMapper.toResponse(analysis, null, null);

        assertThat(response.configurationPublicId()).isNull();
        assertThat(response.configurationName()).isNull();
        assertThat(response.cvPublicId()).isNull();
        assertThat(response.cvFileName()).isNull();
        assertThat(response.result().relevance()).isEqualTo("Encaja con lo que buscas");
        assertThat(response.analyzedAt()).isEqualTo(ANALYZED_AT);
    }
}
