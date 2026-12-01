package com.joblens.analysis.domain.service;

import com.joblens.analysis.domain.analyzing.OfferAnalyzer;
import com.joblens.analysis.domain.entity.Analysis;
import com.joblens.analysis.domain.entity.AnalysisId;
import com.joblens.analysis.domain.entity.AnalysisResult;
import com.joblens.analysis.domain.exception.AnalysisAlreadyExistsException;
import com.joblens.analysis.domain.exception.AnalysisLimitExceededException;
import com.joblens.analysis.domain.exception.AnalysisUnavailableException;
import com.joblens.analysis.domain.exception.OfferForAnalysisNotFoundException;
import com.joblens.analysis.domain.exception.SearchProcessForAnalysisNotFoundException;
import com.joblens.analysis.domain.exception.SearchProcessWithoutConfigurationForAnalysisException;
import com.joblens.analysis.domain.exception.SearchProcessWithoutCvException;
import com.joblens.analysis.domain.repository.AnalysisRepository;
import com.joblens.analysis.infrastructure.AnalysisLimitProperties;
import com.joblens.analysis.web.dto.response.AnalysisResponse;
import com.joblens.analysis.web.dto.response.AnalysisResultResponse;
import com.joblens.authentication.api.AuthenticatedUser;
import com.joblens.configuration.api.ConfigurationApi;
import com.joblens.configuration.api.ConfigurationCriteria;
import com.joblens.configuration.api.ConfigurationReference;
import com.joblens.configuration.api.ConfigurationWorkMode;
import com.joblens.cv.api.CvApi;
import com.joblens.cv.api.CvReference;
import com.joblens.infrastructure.llm.LlmClientException;
import com.joblens.offer.api.OfferApi;
import com.joblens.offer.api.OfferData;
import com.joblens.offer.api.OfferWorkMode;
import com.joblens.searchprocess.api.SearchProcessApi;
import com.joblens.searchprocess.api.SearchProcessCurrentState;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AnalysisServiceTest {

    private static final long USER_ID = 42L;
    private static final long SEARCH_PROCESS_ID = 7L;
    private static final long OFFER_ID = 11L;
    private static final AuthenticatedUser AUTHENTICATED_USER = new AuthenticatedUser(USER_ID, UUID.randomUUID());
    private static final UUID SEARCH_PROCESS_PUBLIC_ID = UUID.randomUUID();
    private static final UUID OFFER_PUBLIC_ID = UUID.randomUUID();
    private static final Instant ANALYZED_AT = Instant.parse("2026-02-01T09:00:00Z");
    private static final ConfigurationReference JAVA_CONFIGURATION =
            new ConfigurationReference(3L, UUID.randomUUID(), "Java Madrid");
    private static final ConfigurationReference KOTLIN_CONFIGURATION =
            new ConfigurationReference(4L, UUID.randomUUID(), "Kotlin Madrid");
    private static final CvReference JAVA_CV = new CvReference(21L, UUID.randomUUID(), "cv-java.pdf");
    private static final CvReference KOTLIN_CV = new CvReference(22L, UUID.randomUUID(), "cv-kotlin.pdf");
    private static final OfferData OFFER = new OfferData(OFFER_ID, "Java developer", "Build REST APIs",
            "Java, Spring Boot", "3-5 years", "Madrid", OfferWorkMode.HYBRID, "Acme");
    private static final ConfigurationCriteria CRITERIA = new ConfigurationCriteria("Java developer",
            "Backend roles", "Java, Spring Boot", "PHP", "3-5 years", "Madrid", ConfigurationWorkMode.HYBRID);
    private static final String CV_TEXT = "Jane Doe, Java developer";
    private static final AnalysisResult RESULT = new AnalysisResult("Encaja con lo que buscas",
            "Destaca Spring Boot", "Cinco años con Java", "No muestras Kubernetes", "Añade tus APIs REST");
    private static final AnalysisId CURRENT_KEY =
            new AnalysisId(SEARCH_PROCESS_ID, OFFER_ID, JAVA_CONFIGURATION.id(), JAVA_CV.id());

    @Mock
    private AnalysisRepository analysisRepository;

    @Mock
    private SearchProcessApi searchProcessApi;

    @Mock
    private OfferApi offerApi;

    @Mock
    private ConfigurationApi configurationApi;

    @Mock
    private CvApi cvApi;

    @Mock
    private OfferAnalyzer offerAnalyzer;

    private AnalysisRateLimiter analysisRateLimiter;

    private AnalysisService analysisService;

    // A limit of one makes a single recorded attempt observable: the next acquire throws.
    @BeforeEach
    void setUp() {
        analysisRateLimiter = new AnalysisRateLimiter(new AnalysisLimitProperties(1),
                Clock.fixed(ANALYZED_AT, ZoneOffset.UTC));
        analysisService = new AnalysisService(analysisRepository, searchProcessApi, offerApi, configurationApi, cvApi,
                offerAnalyzer, analysisRateLimiter, new AnalysisMapperImpl());
    }

    // list

    @Test
    void list_severalAnalyses_returnsResponsesInRepositoryOrder() {
        givenOwnProcess();
        givenEvaluatedOffer();
        Analysis newest = analysis(JAVA_CONFIGURATION.id(), KOTLIN_CV.id(), Instant.parse("2026-02-02T09:00:00Z"));
        Analysis oldest = analysis(KOTLIN_CONFIGURATION.id(), JAVA_CV.id(), ANALYZED_AT);
        when(analysisRepository.findAllBySearchProcessIdAndOfferIdOrderByCreatedAtDesc(SEARCH_PROCESS_ID, OFFER_ID))
                .thenReturn(List.of(newest, oldest));
        when(configurationApi.findReferencesByIds(Set.of(JAVA_CONFIGURATION.id(), KOTLIN_CONFIGURATION.id())))
                .thenReturn(Map.of(JAVA_CONFIGURATION.id(), JAVA_CONFIGURATION,
                        KOTLIN_CONFIGURATION.id(), KOTLIN_CONFIGURATION));
        when(cvApi.findReferencesByIds(Set.of(JAVA_CV.id(), KOTLIN_CV.id())))
                .thenReturn(Map.of(JAVA_CV.id(), JAVA_CV, KOTLIN_CV.id(), KOTLIN_CV));

        List<AnalysisResponse> responses =
                analysisService.list(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID, OFFER_PUBLIC_ID);

        assertThat(responses).containsExactly(
                new AnalysisResponse(JAVA_CONFIGURATION.publicId(), "Java Madrid", KOTLIN_CV.publicId(),
                        "cv-kotlin.pdf", resultResponse(), Instant.parse("2026-02-02T09:00:00Z")),
                new AnalysisResponse(KOTLIN_CONFIGURATION.publicId(), "Kotlin Madrid", JAVA_CV.publicId(),
                        "cv-java.pdf", resultResponse(), ANALYZED_AT));
    }

    @Test
    void list_noAnalyses_returnsEmptyList() {
        givenOwnProcess();
        givenEvaluatedOffer();
        when(analysisRepository.findAllBySearchProcessIdAndOfferIdOrderByCreatedAtDesc(SEARCH_PROCESS_ID, OFFER_ID))
                .thenReturn(List.of());

        assertThat(analysisService.list(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID, OFFER_PUBLIC_ID)).isEmpty();
    }

    @Test
    void list_offerNotFoundForProcess_throwsOfferForAnalysisNotFoundException() {
        givenOwnProcess();
        when(offerApi.findEvaluatedOffer(SEARCH_PROCESS_ID, OFFER_PUBLIC_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> analysisService.list(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID, OFFER_PUBLIC_ID))
                .isInstanceOf(OfferForAnalysisNotFoundException.class);
        verifyNoInteractions(analysisRepository);
    }

    // Also covers another user's process: the lookup is scoped to the authenticated user's id.
    @Test
    void list_processNotFoundForUser_throwsSearchProcessForAnalysisNotFoundException() {
        givenProcessNotFound();

        assertThatThrownBy(() -> analysisService.list(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID, OFFER_PUBLIC_ID))
                .isInstanceOf(SearchProcessForAnalysisNotFoundException.class);
        verifyNoInteractions(offerApi, analysisRepository);
    }

    // generate

    // Strict stubs fail if the analyzer gets another offer, criteria or CV text, so the stub also checks the input.
    @Test
    void generate_processWithConfigurationAndCv_savesNewAnalysisAndReturnsIt() {
        givenReadyToAnalyze(true);
        when(offerAnalyzer.analyze(OFFER, CRITERIA, CV_TEXT)).thenReturn(RESULT);
        givenSaveSetsCreatedAt();

        AnalysisResponse response = generate();

        Analysis saved = captureSavedAnalysis();
        assertThat(saved.getId()).isEqualTo(CURRENT_KEY);
        assertThat(saved.getResult()).isEqualTo(RESULT);
        assertThat(response).isEqualTo(new AnalysisResponse(JAVA_CONFIGURATION.publicId(), "Java Madrid",
                JAVA_CV.publicId(), "cv-java.pdf", resultResponse(), ANALYZED_AT));
    }

    @Test
    void generate_pausedProcess_savesNewAnalysis() {
        givenReadyToAnalyze(false);
        when(offerAnalyzer.analyze(OFFER, CRITERIA, CV_TEXT)).thenReturn(RESULT);
        givenSaveSetsCreatedAt();

        generate();

        assertThat(captureSavedAnalysis().getId()).isEqualTo(CURRENT_KEY);
    }

    // Also covers another user's process: the lookup is scoped to the authenticated user's id.
    @Test
    void generate_processNotFoundForUser_throwsSearchProcessForAnalysisNotFoundException() {
        givenProcessNotFound();

        assertThatThrownBy(this::generate).isInstanceOf(SearchProcessForAnalysisNotFoundException.class);
        verifyNoInteractions(offerApi, analysisRepository, offerAnalyzer);
    }

    // The offer is checked before the process state, so a missing offer wins over a missing configuration.
    @Test
    void generate_offerNotFoundForProcess_throwsOfferForAnalysisNotFoundExceptionBeforeCheckingState() {
        givenOwnProcess();
        when(offerApi.findEvaluatedOffer(SEARCH_PROCESS_ID, OFFER_PUBLIC_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(this::generate).isInstanceOf(OfferForAnalysisNotFoundException.class);
        verify(searchProcessApi, never()).findCurrentStateById(anyLong());
        verifyNoInteractions(analysisRepository, offerAnalyzer);
    }

    @Test
    void generate_processDeletedAfterOwnershipCheck_throwsSearchProcessForAnalysisNotFoundException() {
        givenOwnProcess();
        givenEvaluatedOffer();
        when(searchProcessApi.findCurrentStateById(SEARCH_PROCESS_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(this::generate).isInstanceOf(SearchProcessForAnalysisNotFoundException.class);
        verifyNoInteractions(analysisRepository, offerAnalyzer);
    }

    // The CV is missing too, so the configuration is checked first.
    @Test
    void generate_processWithoutConfiguration_throwsSearchProcessWithoutConfigurationForAnalysisException() {
        givenOwnProcess();
        givenEvaluatedOffer();
        givenCurrentState(true, null, null);

        assertThatThrownBy(this::generate)
                .isInstanceOf(SearchProcessWithoutConfigurationForAnalysisException.class);
        verifyNoInteractions(analysisRepository, offerAnalyzer);
    }

    @Test
    void generate_processWithoutCv_throwsSearchProcessWithoutCvException() {
        givenOwnProcess();
        givenEvaluatedOffer();
        givenCurrentState(true, JAVA_CONFIGURATION.id(), null);

        assertThatThrownBy(this::generate).isInstanceOf(SearchProcessWithoutCvException.class);
        verifyNoInteractions(analysisRepository, cvApi, offerAnalyzer);
    }

    @Test
    void generate_analysisAlreadyExists_throwsAnalysisAlreadyExistsWithoutAnalyzing() {
        givenOwnProcess();
        givenEvaluatedOffer();
        givenCurrentState(true, JAVA_CONFIGURATION.id(), JAVA_CV.id());
        when(analysisRepository.existsById(CURRENT_KEY)).thenReturn(true);

        assertThatThrownBy(this::generate).isInstanceOf(AnalysisAlreadyExistsException.class);
        verifyNoInteractions(offerAnalyzer);
        verify(analysisRepository, never()).saveAndFlush(any());
    }

    // The process's CV must belong to its owner; a CV of another user means inconsistent data, not a user error.
    @Test
    void generate_cvNotOwnedByUser_throwsIllegalStateExceptionWithoutAnalyzing() {
        givenOwnProcess();
        givenEvaluatedOffer();
        givenCurrentState(true, JAVA_CONFIGURATION.id(), JAVA_CV.id());
        when(configurationApi.findCriteriaById(JAVA_CONFIGURATION.id())).thenReturn(Optional.of(CRITERIA));
        when(cvApi.findOwnedCvContentByUser(JAVA_CV.id(), USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(this::generate).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(offerAnalyzer);
        verify(analysisRepository, never()).saveAndFlush(any());
    }

    @Test
    void generate_userAtAnalysisLimit_throwsAnalysisLimitExceededWithoutAnalyzing() {
        analysisRateLimiter.acquire(USER_ID);
        givenReadyToAnalyze(true);

        assertThatThrownBy(this::generate).isInstanceOf(AnalysisLimitExceededException.class);
        verifyNoInteractions(offerAnalyzer);
        verify(analysisRepository, never()).saveAndFlush(any());
    }

    @Test
    void generate_llmCallFails_throwsAnalysisUnavailableAndSavesNothing() {
        givenReadyToAnalyze(true);
        when(offerAnalyzer.analyze(OFFER, CRITERIA, CV_TEXT)).thenThrow(new LlmClientException("Groq returned HTTP 503"));

        assertThatThrownBy(this::generate).isInstanceOf(AnalysisUnavailableException.class);
        verify(analysisRepository, never()).saveAndFlush(any());
    }

    // The quota may already be spent when Groq fails, so the attempt counts.
    @Test
    void generate_llmCallFails_consumesAnalysisQuota() {
        givenReadyToAnalyze(true);
        when(offerAnalyzer.analyze(OFFER, CRITERIA, CV_TEXT)).thenThrow(new LlmClientException("Groq returned HTTP 503"));
        assertThatThrownBy(this::generate).isInstanceOf(AnalysisUnavailableException.class);

        assertThatThrownBy(() -> analysisRateLimiter.acquire(USER_ID))
                .isInstanceOf(AnalysisLimitExceededException.class);
    }

    @Test
    void generate_analysisAlreadyExists_doesNotConsumeAnalysisQuota() {
        givenOwnProcess();
        givenEvaluatedOffer();
        givenCurrentState(true, JAVA_CONFIGURATION.id(), JAVA_CV.id());
        when(analysisRepository.existsById(CURRENT_KEY)).thenReturn(true);
        assertThatThrownBy(this::generate).isInstanceOf(AnalysisAlreadyExistsException.class);

        assertThatCode(() -> analysisRateLimiter.acquire(USER_ID)).doesNotThrowAnyException();
    }

    @Test
    void generate_processWithoutCv_doesNotConsumeAnalysisQuota() {
        givenOwnProcess();
        givenEvaluatedOffer();
        givenCurrentState(true, JAVA_CONFIGURATION.id(), null);
        assertThatThrownBy(this::generate).isInstanceOf(SearchProcessWithoutCvException.class);

        assertThatCode(() -> analysisRateLimiter.acquire(USER_ID)).doesNotThrowAnyException();
    }

    @Test
    void generate_offerNotFoundForProcess_doesNotConsumeAnalysisQuota() {
        givenOwnProcess();
        when(offerApi.findEvaluatedOffer(SEARCH_PROCESS_ID, OFFER_PUBLIC_ID)).thenReturn(Optional.empty());
        assertThatThrownBy(this::generate).isInstanceOf(OfferForAnalysisNotFoundException.class);

        assertThatCode(() -> analysisRateLimiter.acquire(USER_ID)).doesNotThrowAnyException();
    }

    // Another request saved the same key during the LLM call. The SQLException is nested as Hibernate nests it.
    @Test
    void generate_uniqueViolationOnSave_throwsAnalysisAlreadyExistsException() {
        givenAnalysisSaveFails(integrityViolation("23505"));

        assertThatThrownBy(this::generate).isInstanceOf(AnalysisAlreadyExistsException.class);
    }

    // For example a foreign key violation when the process was deleted during the LLM call.
    @Test
    void generate_otherIntegrityViolationOnSave_rethrowsItUnchanged() {
        DataIntegrityViolationException violation = integrityViolation("23503");
        givenAnalysisSaveFails(violation);

        assertThatThrownBy(this::generate).isSameAs(violation);
    }

    private AnalysisResponse generate() {
        return analysisService.generate(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID, OFFER_PUBLIC_ID);
    }

    // Everything before the limit check succeeds: own process, evaluated offer, configuration, CV, no analysis yet.
    private void givenReadyToAnalyze(boolean active) {
        givenOwnProcess();
        givenEvaluatedOffer();
        givenCurrentState(active, JAVA_CONFIGURATION.id(), JAVA_CV.id());
        when(analysisRepository.existsById(CURRENT_KEY)).thenReturn(false);
        when(configurationApi.findCriteriaById(JAVA_CONFIGURATION.id())).thenReturn(Optional.of(CRITERIA));
        when(cvApi.findOwnedCvContentByUser(JAVA_CV.id(), USER_ID)).thenReturn(Optional.of(CV_TEXT));
        when(configurationApi.findReferencesByIds(Set.of(JAVA_CONFIGURATION.id())))
                .thenReturn(Map.of(JAVA_CONFIGURATION.id(), JAVA_CONFIGURATION));
        when(cvApi.findReferencesByIds(Set.of(JAVA_CV.id()))).thenReturn(Map.of(JAVA_CV.id(), JAVA_CV));
    }

    private void givenAnalysisSaveFails(DataIntegrityViolationException violation) {
        givenReadyToAnalyze(true);
        when(offerAnalyzer.analyze(OFFER, CRITERIA, CV_TEXT)).thenReturn(RESULT);
        when(analysisRepository.saveAndFlush(any(Analysis.class))).thenThrow(violation);
    }

    // Sets createdAt as @CreationTimestamp does when the row is inserted.
    private void givenSaveSetsCreatedAt() {
        when(analysisRepository.saveAndFlush(any(Analysis.class))).thenAnswer(invocation -> {
            Analysis analysis = invocation.getArgument(0);
            ReflectionTestUtils.setField(analysis, "createdAt", ANALYZED_AT);
            return analysis;
        });
    }

    private Analysis captureSavedAnalysis() {
        ArgumentCaptor<Analysis> captor = ArgumentCaptor.forClass(Analysis.class);
        verify(analysisRepository).saveAndFlush(captor.capture());
        return captor.getValue();
    }

    private void givenCurrentState(boolean active, Long configurationId, Long cvId) {
        when(searchProcessApi.findCurrentStateById(SEARCH_PROCESS_ID))
                .thenReturn(Optional.of(new SearchProcessCurrentState(active, configurationId, cvId)));
    }

    private void givenEvaluatedOffer() {
        when(offerApi.findEvaluatedOffer(SEARCH_PROCESS_ID, OFFER_PUBLIC_ID)).thenReturn(Optional.of(OFFER));
    }

    private void givenOwnProcess() {
        when(searchProcessApi.findOwnedSearchProcessIdByUser(SEARCH_PROCESS_PUBLIC_ID, USER_ID))
                .thenReturn(Optional.of(SEARCH_PROCESS_ID));
    }

    private void givenProcessNotFound() {
        when(searchProcessApi.findOwnedSearchProcessIdByUser(SEARCH_PROCESS_PUBLIC_ID, USER_ID))
                .thenReturn(Optional.empty());
    }

    private static Analysis analysis(Long configurationId, Long cvId, Instant createdAt) {
        Analysis analysis = new Analysis(SEARCH_PROCESS_ID, OFFER_ID, configurationId, cvId, RESULT);
        ReflectionTestUtils.setField(analysis, "createdAt", createdAt);
        return analysis;
    }

    private static AnalysisResultResponse resultResponse() {
        return new AnalysisResultResponse(RESULT.relevance(), RESULT.applicationTips(), RESULT.cvStrengths(),
                RESULT.cvGaps(), RESULT.cvSuggestions());
    }

    private static DataIntegrityViolationException integrityViolation(String sqlState) {
        return new DataIntegrityViolationException("could not execute statement",
                new RuntimeException("constraint violation", new SQLException("violation", sqlState)));
    }
}
