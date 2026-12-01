package com.joblens.searchprocess.domain.service;

import com.joblens.analysis.api.AnalysisApi;
import com.joblens.authentication.api.AuthenticatedUser;
import com.joblens.configuration.api.ConfigurationApi;
import com.joblens.cv.api.CvApi;
import com.joblens.offer.api.OfferApi;
import com.joblens.searchprocess.api.SearchProcessActivated;
import com.joblens.searchprocess.api.SearchProcessCurrentState;
import com.joblens.searchprocess.domain.entity.SearchProcess;
import com.joblens.searchprocess.domain.entity.SearchProcessStatus;
import com.joblens.searchprocess.domain.exception.ConfigurationToAssignNotFoundException;
import com.joblens.searchprocess.domain.exception.CvToAssignNotFoundException;
import com.joblens.searchprocess.domain.exception.SearchProcessLimitReachedException;
import com.joblens.searchprocess.domain.exception.SearchProcessNotFoundException;
import com.joblens.searchprocess.domain.repository.SearchProcessRepository;
import com.joblens.searchprocess.infrastructure.SearchProcessProperties;
import com.joblens.searchprocess.web.dto.response.SearchProcessResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SearchProcessServiceTest {

    private static final long USER_ID = 42L;
    private static final int MAX_PER_USER = 5;
    private static final long SEARCH_PROCESS_ID = 3L;
    private static final AuthenticatedUser AUTHENTICATED_USER = new AuthenticatedUser(USER_ID, UUID.randomUUID());
    private static final String NAME = "Backend jobs";
    private static final String DESCRIPTION = "Java backend roles in Madrid";
    private static final Instant CREATED_AT = Instant.parse("2026-01-15T10:00:00Z");
    private static final Instant UPDATED_AT = Instant.parse("2026-02-20T12:30:00Z");

    @Mock
    private SearchProcessRepository searchProcessRepository;

    @Mock
    private CvApi cvApi;

    @Mock
    private ConfigurationApi configurationApi;

    @Mock
    private OfferApi offerApi;

    @Mock
    private AnalysisApi analysisApi;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private SearchProcessService searchProcessService;

    @BeforeEach
    void setUp() {
        searchProcessService = new SearchProcessService(searchProcessRepository, cvApi, configurationApi, offerApi,
                analysisApi, eventPublisher, new SearchProcessProperties(MAX_PER_USER));
    }

    // create

    @Test
    void create_oneBelowLimit_locksUserBeforeCountingAndSaves() {
        when(searchProcessRepository.countByUserId(USER_ID)).thenReturn((long) MAX_PER_USER - 1);
        when(searchProcessRepository.save(any(SearchProcess.class))).thenAnswer(returnsFirstArg());

        searchProcessService.create(AUTHENTICATED_USER, NAME, DESCRIPTION);

        InOrder inOrder = inOrder(searchProcessRepository);
        inOrder.verify(searchProcessRepository).lockByUserId(USER_ID);
        inOrder.verify(searchProcessRepository).countByUserId(USER_ID);
        inOrder.verify(searchProcessRepository).save(any(SearchProcess.class));
    }

    // Also covers users who had more processes before the limit existed: they keep them but cannot add more.
    @ParameterizedTest
    @ValueSource(longs = {MAX_PER_USER, MAX_PER_USER + 1})
    void create_userAtOrAboveLimit_throwsSearchProcessLimitReachedAndSavesNothing(long existing) {
        when(searchProcessRepository.countByUserId(USER_ID)).thenReturn(existing);

        assertThatThrownBy(() -> searchProcessService.create(AUTHENTICATED_USER, NAME, DESCRIPTION))
                .isInstanceOf(SearchProcessLimitReachedException.class);
        verify(searchProcessRepository, never()).save(any());
    }

    @Test
    void create_validValues_savesActiveProcessForUserAndReturnsResponse() {
        when(searchProcessRepository.save(any(SearchProcess.class))).thenAnswer(returnsFirstArg());

        SearchProcessResponse response = searchProcessService.create(AUTHENTICATED_USER, NAME, DESCRIPTION);

        SearchProcess saved = captureSavedSearchProcess();
        assertThat(saved.getUserId()).isEqualTo(USER_ID);
        assertThat(saved.getName()).isEqualTo(NAME);
        assertThat(saved.getDescription()).isEqualTo(DESCRIPTION);
        assertThat(saved.getStatus()).isEqualTo(SearchProcessStatus.ACTIVE);
        assertThat(response.publicId()).isEqualTo(saved.getPublicId());
        assertThat(response.name()).isEqualTo(NAME);
        assertThat(response.description()).isEqualTo(DESCRIPTION);
        assertThat(response.status()).isEqualTo(SearchProcessStatus.ACTIVE);
    }

    @Test
    void create_nameWithSurroundingSpaces_savesTrimmedName() {
        when(searchProcessRepository.save(any(SearchProcess.class))).thenAnswer(returnsFirstArg());

        searchProcessService.create(AUTHENTICATED_USER, "  Backend jobs  ", DESCRIPTION);

        assertThat(captureSavedSearchProcess().getName()).isEqualTo("Backend jobs");
    }

    @Test
    void create_descriptionWithSurroundingSpaces_savesTrimmedDescription() {
        when(searchProcessRepository.save(any(SearchProcess.class))).thenAnswer(returnsFirstArg());

        searchProcessService.create(AUTHENTICATED_USER, NAME, "  text  ");

        assertThat(captureSavedSearchProcess().getDescription()).isEqualTo("text");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void create_nullOrBlankDescription_savesNullDescription(String description) {
        when(searchProcessRepository.save(any(SearchProcess.class))).thenAnswer(returnsFirstArg());

        searchProcessService.create(AUTHENTICATED_USER, NAME, description);

        assertThat(captureSavedSearchProcess().getDescription()).isNull();
    }

    // list

    @Test
    void list_severalProcesses_returnsResponsesInRepositoryOrder() {
        SearchProcess newest = new SearchProcess(USER_ID, "Newest", DESCRIPTION);
        SearchProcess oldest = new SearchProcess(USER_ID, "Oldest", null);
        oldest.pause();
        when(searchProcessRepository.findByUserIdOrderByCreatedAtDesc(USER_ID)).thenReturn(List.of(newest, oldest));

        List<SearchProcessResponse> responses = searchProcessService.list(AUTHENTICATED_USER);

        assertThat(responses).extracting(SearchProcessResponse::publicId)
                .containsExactly(newest.getPublicId(), oldest.getPublicId());
        assertThat(responses).extracting(SearchProcessResponse::name)
                .containsExactly("Newest", "Oldest");
        assertThat(responses).extracting(SearchProcessResponse::description)
                .containsExactly(DESCRIPTION, null);
        assertThat(responses).extracting(SearchProcessResponse::status)
                .containsExactly(SearchProcessStatus.ACTIVE, SearchProcessStatus.PAUSED);
    }

    @Test
    void list_noProcesses_returnsEmptyList() {
        when(searchProcessRepository.findByUserIdOrderByCreatedAtDesc(USER_ID)).thenReturn(List.of());

        assertThat(searchProcessService.list(AUTHENTICATED_USER)).isEmpty();
    }

    // get

    @Test
    void get_ownProcess_returnsResponseWithAllFieldsMapped() {
        SearchProcess searchProcess = givenOwnProcess();
        searchProcess.pause();
        ReflectionTestUtils.setField(searchProcess, "createdAt", CREATED_AT);
        ReflectionTestUtils.setField(searchProcess, "updatedAt", UPDATED_AT);

        SearchProcessResponse response = searchProcessService.get(AUTHENTICATED_USER, searchProcess.getPublicId());

        assertThat(response).isEqualTo(new SearchProcessResponse(searchProcess.getPublicId(), NAME, DESCRIPTION,
                SearchProcessStatus.PAUSED, null, null, CREATED_AT, UPDATED_AT));
    }

    @Test
    void get_processWithCv_returnsCvPublicId() {
        SearchProcess searchProcess = givenOwnProcess();
        searchProcess.assignCv(7L);
        UUID cvPublicId = UUID.randomUUID();
        when(cvApi.findPublicIdById(7L)).thenReturn(Optional.of(cvPublicId));

        SearchProcessResponse response = searchProcessService.get(AUTHENTICATED_USER, searchProcess.getPublicId());

        assertThat(response.cvPublicId()).isEqualTo(cvPublicId);
    }

    @Test
    void get_processWithoutCv_returnsNullCvPublicIdWithoutCallingCvApi() {
        SearchProcess searchProcess = givenOwnProcess();

        SearchProcessResponse response = searchProcessService.get(AUTHENTICATED_USER, searchProcess.getPublicId());

        assertThat(response.cvPublicId()).isNull();
        verifyNoInteractions(cvApi);
    }

    @Test
    void get_processWithCurrentConfiguration_returnsCurrentConfigurationPublicId() {
        SearchProcess searchProcess = givenOwnProcess();
        searchProcess.assignConfiguration(11L);
        UUID configurationPublicId = UUID.randomUUID();
        when(configurationApi.findPublicIdById(11L)).thenReturn(Optional.of(configurationPublicId));

        SearchProcessResponse response = searchProcessService.get(AUTHENTICATED_USER, searchProcess.getPublicId());

        assertThat(response.currentConfigurationPublicId()).isEqualTo(configurationPublicId);
    }

    @Test
    void get_processWithoutCurrentConfiguration_returnsNullCurrentConfigurationPublicIdWithoutCallingConfigurationApi() {
        SearchProcess searchProcess = givenOwnProcess();

        SearchProcessResponse response = searchProcessService.get(AUTHENTICATED_USER, searchProcess.getPublicId());

        assertThat(response.currentConfigurationPublicId()).isNull();
        verifyNoInteractions(configurationApi);
    }

    // Also covers another user's process: the lookup is scoped to the authenticated user's id.
    @Test
    void get_processNotFoundForUser_throwsSearchProcessNotFoundException() {
        UUID publicId = givenProcessNotFound();

        assertThatThrownBy(() -> searchProcessService.get(AUTHENTICATED_USER, publicId))
                .isInstanceOf(SearchProcessNotFoundException.class);
    }

    // update

    @Test
    void update_ownProcess_updatesNameAndDescriptionAndFlushes() {
        SearchProcess searchProcess = givenOwnProcess();

        SearchProcessResponse response = searchProcessService.update(AUTHENTICATED_USER, searchProcess.getPublicId(),
                "Frontend jobs", "React roles in Barcelona");

        assertThat(searchProcess.getName()).isEqualTo("Frontend jobs");
        assertThat(searchProcess.getDescription()).isEqualTo("React roles in Barcelona");
        assertThat(response.publicId()).isEqualTo(searchProcess.getPublicId());
        assertThat(response.name()).isEqualTo("Frontend jobs");
        assertThat(response.description()).isEqualTo("React roles in Barcelona");
        verify(searchProcessRepository).flush();
    }

    @Test
    void update_nullDescription_clearsDescription() {
        SearchProcess searchProcess = givenOwnProcess();

        SearchProcessResponse response = searchProcessService.update(AUTHENTICATED_USER, searchProcess.getPublicId(),
                NAME, null);

        assertThat(searchProcess.getDescription()).isNull();
        assertThat(response.description()).isNull();
    }

    @Test
    void update_ownProcess_keepsStatusCvAndConfigurationUnchanged() {
        SearchProcess searchProcess = givenOwnProcess();
        searchProcess.assignCv(7L);
        searchProcess.assignConfiguration(9L);

        searchProcessService.update(AUTHENTICATED_USER, searchProcess.getPublicId(), "Frontend jobs", null);

        assertThat(searchProcess.getStatus()).isEqualTo(SearchProcessStatus.ACTIVE);
        assertThat(searchProcess.getCvId()).isEqualTo(7L);
        assertThat(searchProcess.getCurrentConfigurationId()).isEqualTo(9L);
        assertThat(searchProcess.getUserId()).isEqualTo(USER_ID);
    }

    @Test
    void update_pausedProcess_updatesAndKeepsPausedStatus() {
        SearchProcess searchProcess = givenOwnProcess();
        searchProcess.pause();

        SearchProcessResponse response = searchProcessService.update(AUTHENTICATED_USER, searchProcess.getPublicId(),
                "Frontend jobs", DESCRIPTION);

        assertThat(response.name()).isEqualTo("Frontend jobs");
        assertThat(response.status()).isEqualTo(SearchProcessStatus.PAUSED);
    }

    // Also covers another user's process: the lookup is scoped to the authenticated user's id.
    @Test
    void update_processNotFoundForUser_throwsSearchProcessNotFoundException() {
        UUID publicId = givenProcessNotFound();

        assertThatThrownBy(() -> searchProcessService.update(AUTHENTICATED_USER, publicId, NAME, DESCRIPTION))
                .isInstanceOf(SearchProcessNotFoundException.class);
        verify(searchProcessRepository, never()).flush();
    }

    // pause

    @Test
    void pause_activeProcess_returnsPausedResponseAndFlushes() {
        SearchProcess searchProcess = givenOwnProcess();

        SearchProcessResponse response = searchProcessService.pause(AUTHENTICATED_USER, searchProcess.getPublicId());

        assertThat(response.publicId()).isEqualTo(searchProcess.getPublicId());
        assertThat(response.status()).isEqualTo(SearchProcessStatus.PAUSED);
        verify(searchProcessRepository).flush();
    }

    @Test
    void pause_alreadyPausedProcess_returnsPausedResponse() {
        SearchProcess searchProcess = givenOwnProcess();
        searchProcess.pause();

        SearchProcessResponse response = searchProcessService.pause(AUTHENTICATED_USER, searchProcess.getPublicId());

        assertThat(response.status()).isEqualTo(SearchProcessStatus.PAUSED);
    }

    // Also covers another user's process: the lookup is scoped to the authenticated user's id.
    @Test
    void pause_processNotFoundForUser_throwsSearchProcessNotFoundException() {
        UUID publicId = givenProcessNotFound();

        assertThatThrownBy(() -> searchProcessService.pause(AUTHENTICATED_USER, publicId))
                .isInstanceOf(SearchProcessNotFoundException.class);
        verify(searchProcessRepository, never()).flush();
    }

    // resume

    @Test
    void resume_pausedProcess_returnsActiveResponseAndFlushes() {
        SearchProcess searchProcess = givenOwnProcess();
        searchProcess.pause();

        SearchProcessResponse response = searchProcessService.resume(AUTHENTICATED_USER, searchProcess.getPublicId());

        assertThat(response.publicId()).isEqualTo(searchProcess.getPublicId());
        assertThat(response.status()).isEqualTo(SearchProcessStatus.ACTIVE);
        verify(searchProcessRepository).flush();
    }

    @Test
    void resume_alreadyActiveProcess_returnsActiveResponse() {
        SearchProcess searchProcess = givenOwnProcess();

        SearchProcessResponse response = searchProcessService.resume(AUTHENTICATED_USER, searchProcess.getPublicId());

        assertThat(response.status()).isEqualTo(SearchProcessStatus.ACTIVE);
    }

    // Also covers another user's process: the lookup is scoped to the authenticated user's id.
    @Test
    void resume_processNotFoundForUser_throwsSearchProcessNotFoundException() {
        UUID publicId = givenProcessNotFound();

        assertThatThrownBy(() -> searchProcessService.resume(AUTHENTICATED_USER, publicId))
                .isInstanceOf(SearchProcessNotFoundException.class);
        verify(searchProcessRepository, never()).flush();
    }

    // assignCv

    @Test
    void assignCv_ownProcessAndOwnCv_assignsCvIdAndFlushes() {
        SearchProcess searchProcess = givenOwnProcess();
        UUID cvPublicId = UUID.randomUUID();
        when(cvApi.findOwnedCvIdByUser(cvPublicId, USER_ID)).thenReturn(Optional.of(7L));
        when(cvApi.findPublicIdById(7L)).thenReturn(Optional.of(cvPublicId));

        SearchProcessResponse response = searchProcessService.assignCv(AUTHENTICATED_USER,
                searchProcess.getPublicId(), cvPublicId);

        assertThat(searchProcess.getCvId()).isEqualTo(7L);
        assertThat(response.publicId()).isEqualTo(searchProcess.getPublicId());
        assertThat(response.cvPublicId()).isEqualTo(cvPublicId);
        verify(searchProcessRepository).flush();
    }

    @Test
    void assignCv_processWithCv_replacesCvId() {
        SearchProcess searchProcess = givenOwnProcess();
        searchProcess.assignCv(7L);
        UUID cvPublicId = UUID.randomUUID();
        when(cvApi.findOwnedCvIdByUser(cvPublicId, USER_ID)).thenReturn(Optional.of(8L));

        searchProcessService.assignCv(AUTHENTICATED_USER, searchProcess.getPublicId(), cvPublicId);

        assertThat(searchProcess.getCvId()).isEqualTo(8L);
    }

    // Also covers another user's process: the lookup is scoped to the authenticated user's id.
    @Test
    void assignCv_processNotFoundForUser_throwsSearchProcessNotFoundException() {
        UUID publicId = givenProcessNotFound();

        assertThatThrownBy(() -> searchProcessService.assignCv(AUTHENTICATED_USER, publicId, UUID.randomUUID()))
                .isInstanceOf(SearchProcessNotFoundException.class);
        verifyNoInteractions(cvApi);
        verify(searchProcessRepository, never()).flush();
    }

    // Also covers another user's CV: the lookup is scoped to the authenticated user's id.
    @Test
    void assignCv_cvNotFoundForUser_throwsCvToAssignNotFoundExceptionAndKeepsCv() {
        SearchProcess searchProcess = givenOwnProcess();
        searchProcess.assignCv(7L);
        UUID cvPublicId = UUID.randomUUID();
        when(cvApi.findOwnedCvIdByUser(cvPublicId, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> searchProcessService.assignCv(AUTHENTICATED_USER, searchProcess.getPublicId(),
                cvPublicId))
                .isInstanceOf(CvToAssignNotFoundException.class);
        assertThat(searchProcess.getCvId()).isEqualTo(7L);
        verify(searchProcessRepository, never()).flush();
    }

    // assignConfiguration

    @Test
    void assignConfiguration_ownProcessAndProcessConfiguration_assignsConfigurationIdAndFlushes() {
        SearchProcess searchProcess = givenOwnProcess(persistedSearchProcess());
        UUID configurationPublicId = UUID.randomUUID();
        when(configurationApi.findOwnedConfigurationIdBySearchProcess(configurationPublicId, SEARCH_PROCESS_ID))
                .thenReturn(Optional.of(11L));
        when(configurationApi.findPublicIdById(11L)).thenReturn(Optional.of(configurationPublicId));

        SearchProcessResponse response = searchProcessService.assignConfiguration(AUTHENTICATED_USER,
                searchProcess.getPublicId(), configurationPublicId);

        assertThat(searchProcess.getCurrentConfigurationId()).isEqualTo(11L);
        assertThat(response.publicId()).isEqualTo(searchProcess.getPublicId());
        assertThat(response.currentConfigurationPublicId()).isEqualTo(configurationPublicId);
        verify(searchProcessRepository).flush();
    }

    @Test
    void assignConfiguration_processWithConfiguration_replacesConfigurationId() {
        SearchProcess searchProcess = givenOwnProcess(persistedSearchProcess());
        searchProcess.assignConfiguration(11L);
        UUID configurationPublicId = UUID.randomUUID();
        when(configurationApi.findOwnedConfigurationIdBySearchProcess(configurationPublicId, SEARCH_PROCESS_ID))
                .thenReturn(Optional.of(12L));

        searchProcessService.assignConfiguration(AUTHENTICATED_USER, searchProcess.getPublicId(),
                configurationPublicId);

        assertThat(searchProcess.getCurrentConfigurationId()).isEqualTo(12L);
    }

    // Also covers another user's process: the lookup is scoped to the authenticated user's id.
    @Test
    void assignConfiguration_processNotFoundForUser_throwsSearchProcessNotFoundException() {
        UUID publicId = givenProcessNotFound();

        assertThatThrownBy(() -> searchProcessService.assignConfiguration(AUTHENTICATED_USER, publicId,
                UUID.randomUUID()))
                .isInstanceOf(SearchProcessNotFoundException.class);
        verifyNoInteractions(configurationApi);
        verify(searchProcessRepository, never()).flush();
    }

    // Also covers another process's configuration: the lookup is scoped to the search process's id.
    @Test
    void assignConfiguration_configurationNotFoundForProcess_throwsConfigurationToAssignNotFoundExceptionAndKeepsConfiguration() {
        SearchProcess searchProcess = givenOwnProcess(persistedSearchProcess());
        searchProcess.assignConfiguration(11L);
        UUID configurationPublicId = UUID.randomUUID();
        when(configurationApi.findOwnedConfigurationIdBySearchProcess(configurationPublicId, SEARCH_PROCESS_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> searchProcessService.assignConfiguration(AUTHENTICATED_USER,
                searchProcess.getPublicId(), configurationPublicId))
                .isInstanceOf(ConfigurationToAssignNotFoundException.class);
        assertThat(searchProcess.getCurrentConfigurationId()).isEqualTo(11L);
        verify(searchProcessRepository, never()).flush();
    }

    // assignConfiguration: SearchProcessActivated

    @Test
    void assignConfiguration_processWithoutConfiguration_publishesSearchProcessActivated() {
        SearchProcess searchProcess = givenOwnProcess(persistedSearchProcess());
        UUID configurationPublicId = UUID.randomUUID();
        when(configurationApi.findOwnedConfigurationIdBySearchProcess(configurationPublicId, SEARCH_PROCESS_ID))
                .thenReturn(Optional.of(11L));

        searchProcessService.assignConfiguration(AUTHENTICATED_USER, searchProcess.getPublicId(),
                configurationPublicId);

        verify(eventPublisher).publishEvent(new SearchProcessActivated(SEARCH_PROCESS_ID, USER_ID));
    }

    @Test
    void assignConfiguration_processWithConfiguration_doesNotPublishSearchProcessActivated() {
        SearchProcess searchProcess = givenOwnProcess(persistedSearchProcess());
        searchProcess.assignConfiguration(11L);
        UUID configurationPublicId = UUID.randomUUID();
        when(configurationApi.findOwnedConfigurationIdBySearchProcess(configurationPublicId, SEARCH_PROCESS_ID))
                .thenReturn(Optional.of(12L));

        searchProcessService.assignConfiguration(AUTHENTICATED_USER, searchProcess.getPublicId(),
                configurationPublicId);

        verifyNoInteractions(eventPublisher);
    }

    @Test
    void assignConfiguration_processNotFoundForUser_doesNotPublishSearchProcessActivated() {
        UUID publicId = givenProcessNotFound();

        assertThatThrownBy(() -> searchProcessService.assignConfiguration(AUTHENTICATED_USER, publicId,
                UUID.randomUUID()))
                .isInstanceOf(SearchProcessNotFoundException.class);
        verifyNoInteractions(eventPublisher);
    }

    // The process has no configuration, so a successful assignment would publish.
    @Test
    void assignConfiguration_configurationNotFoundForProcess_doesNotPublishSearchProcessActivated() {
        SearchProcess searchProcess = givenOwnProcess(persistedSearchProcess());
        UUID configurationPublicId = UUID.randomUUID();
        when(configurationApi.findOwnedConfigurationIdBySearchProcess(configurationPublicId, SEARCH_PROCESS_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> searchProcessService.assignConfiguration(AUTHENTICATED_USER,
                searchProcess.getPublicId(), configurationPublicId))
                .isInstanceOf(ConfigurationToAssignNotFoundException.class);
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void resume_pausedProcess_doesNotPublishSearchProcessActivated() {
        SearchProcess searchProcess = givenOwnProcess(persistedSearchProcess());
        searchProcess.assignConfiguration(11L);
        searchProcess.pause();

        searchProcessService.resume(AUTHENTICATED_USER, searchProcess.getPublicId());

        verifyNoInteractions(eventPublisher);
    }

    @Test
    void pause_activeProcess_doesNotPublishSearchProcessActivated() {
        SearchProcess searchProcess = givenOwnProcess();

        searchProcessService.pause(AUTHENTICATED_USER, searchProcess.getPublicId());

        verifyNoInteractions(eventPublisher);
    }

    @Test
    void update_ownProcess_doesNotPublishSearchProcessActivated() {
        SearchProcess searchProcess = givenOwnProcess();

        searchProcessService.update(AUTHENTICATED_USER, searchProcess.getPublicId(), NAME, DESCRIPTION);

        verifyNoInteractions(eventPublisher);
    }

    // delete

    @Test
    void delete_ownProcess_deletesAnalysesAndOfferDataClearsCurrentConfigurationFlushesAndDeletesConfigurationsThenProcess() {
        SearchProcess searchProcess = givenOwnProcess(persistedSearchProcess());
        searchProcess.assignConfiguration(11L);
        // The offer data must be deleted before the current configuration is cleared.
        doAnswer(invocation -> {
            assertThat(searchProcess.getCurrentConfigurationId()).isEqualTo(11L);
            return null;
        }).when(offerApi).deleteAllForSearchProcesses(List.of(SEARCH_PROCESS_ID));
        // The current configuration must already be cleared when the flush runs.
        doAnswer(invocation -> {
            assertThat(searchProcess.getCurrentConfigurationId()).isNull();
            return null;
        }).when(searchProcessRepository).flush();

        searchProcessService.delete(AUTHENTICATED_USER, searchProcess.getPublicId());

        assertThat(searchProcess.getCurrentConfigurationId()).isNull();
        InOrder inOrder = inOrder(analysisApi, offerApi, searchProcessRepository, configurationApi);
        inOrder.verify(analysisApi).deleteAllForSearchProcesses(List.of(SEARCH_PROCESS_ID));
        inOrder.verify(offerApi).deleteAllForSearchProcesses(List.of(SEARCH_PROCESS_ID));
        inOrder.verify(searchProcessRepository).flush();
        inOrder.verify(configurationApi).deleteAllForSearchProcesses(List.of(SEARCH_PROCESS_ID));
        inOrder.verify(searchProcessRepository).delete(searchProcess);
    }

    // Also covers another user's process: the lookup is scoped to the authenticated user's id.
    @Test
    void delete_processNotFoundForUser_throwsSearchProcessNotFoundException() {
        UUID publicId = givenProcessNotFound();

        assertThatThrownBy(() -> searchProcessService.delete(AUTHENTICATED_USER, publicId))
                .isInstanceOf(SearchProcessNotFoundException.class);
        verifyNoInteractions(configurationApi, offerApi, analysisApi);
        verify(searchProcessRepository, never()).delete(any());
    }

    // deleteAllForUser

    @Test
    void deleteAllForUser_userWithProcesses_deletesAnalysesAndOfferDataClearsCurrentConfigurationsDeletesConfigurationsThenProcesses() {
        List<Long> searchProcessIds = List.of(SEARCH_PROCESS_ID, 8L);
        when(searchProcessRepository.findIdsByUserId(USER_ID)).thenReturn(searchProcessIds);

        searchProcessService.deleteAllForUser(USER_ID);

        InOrder inOrder = inOrder(analysisApi, offerApi, searchProcessRepository, configurationApi);
        inOrder.verify(analysisApi).deleteAllForSearchProcesses(searchProcessIds);
        inOrder.verify(offerApi).deleteAllForSearchProcesses(searchProcessIds);
        inOrder.verify(searchProcessRepository).clearCurrentConfigurationByUserId(USER_ID);
        inOrder.verify(configurationApi).deleteAllForSearchProcesses(searchProcessIds);
        inOrder.verify(searchProcessRepository).deleteAllByUserId(USER_ID);
    }

    @Test
    void deleteAllForUser_userWithoutProcesses_runsSameStepsWithNoIds() {
        when(searchProcessRepository.findIdsByUserId(USER_ID)).thenReturn(List.of());

        searchProcessService.deleteAllForUser(USER_ID);

        InOrder inOrder = inOrder(analysisApi, offerApi, searchProcessRepository, configurationApi);
        inOrder.verify(analysisApi).deleteAllForSearchProcesses(List.of());
        inOrder.verify(offerApi).deleteAllForSearchProcesses(List.of());
        inOrder.verify(searchProcessRepository).clearCurrentConfigurationByUserId(USER_ID);
        inOrder.verify(configurationApi).deleteAllForSearchProcesses(List.of());
        inOrder.verify(searchProcessRepository).deleteAllByUserId(USER_ID);
    }

    // findOwnedSearchProcessIdByUser

    @Test
    void findOwnedSearchProcessIdByUser_ownProcess_returnsInternalId() {
        UUID publicId = UUID.randomUUID();
        when(searchProcessRepository.findIdByPublicIdAndUserId(publicId, USER_ID)).thenReturn(Optional.of(7L));

        Optional<Long> searchProcessId = searchProcessService.findOwnedSearchProcessIdByUser(publicId, USER_ID);

        assertThat(searchProcessId).contains(7L);
    }

    // Also covers another user's process: the lookup is scoped to the given user's id.
    @Test
    void findOwnedSearchProcessIdByUser_processNotFoundForUser_returnsEmpty() {
        UUID publicId = UUID.randomUUID();
        when(searchProcessRepository.findIdByPublicIdAndUserId(publicId, USER_ID)).thenReturn(Optional.empty());

        assertThat(searchProcessService.findOwnedSearchProcessIdByUser(publicId, USER_ID)).isEmpty();
    }

    // findCurrentStateById

    @Test
    void findCurrentStateById_activeProcessWithConfiguration_returnsActiveAndConfigurationId() {
        SearchProcess searchProcess = new SearchProcess(USER_ID, NAME, DESCRIPTION);
        searchProcess.assignConfiguration(11L);
        when(searchProcessRepository.findById(SEARCH_PROCESS_ID)).thenReturn(Optional.of(searchProcess));

        assertThat(searchProcessService.findCurrentStateById(SEARCH_PROCESS_ID))
                .contains(new SearchProcessCurrentState(true, 11L, null));
    }

    @Test
    void findCurrentStateById_activeProcessWithoutConfiguration_returnsActiveAndNullConfigurationId() {
        SearchProcess searchProcess = new SearchProcess(USER_ID, NAME, DESCRIPTION);
        when(searchProcessRepository.findById(SEARCH_PROCESS_ID)).thenReturn(Optional.of(searchProcess));

        assertThat(searchProcessService.findCurrentStateById(SEARCH_PROCESS_ID))
                .contains(new SearchProcessCurrentState(true, null, null));
    }

    @Test
    void findCurrentStateById_pausedProcessWithConfiguration_returnsNotActiveAndConfigurationId() {
        SearchProcess searchProcess = new SearchProcess(USER_ID, NAME, DESCRIPTION);
        searchProcess.assignConfiguration(11L);
        searchProcess.pause();
        when(searchProcessRepository.findById(SEARCH_PROCESS_ID)).thenReturn(Optional.of(searchProcess));

        assertThat(searchProcessService.findCurrentStateById(SEARCH_PROCESS_ID))
                .contains(new SearchProcessCurrentState(false, 11L, null));
    }

    @Test
    void findCurrentStateById_pausedProcessWithoutConfiguration_returnsNotActiveAndNullConfigurationId() {
        SearchProcess searchProcess = new SearchProcess(USER_ID, NAME, DESCRIPTION);
        searchProcess.pause();
        when(searchProcessRepository.findById(SEARCH_PROCESS_ID)).thenReturn(Optional.of(searchProcess));

        assertThat(searchProcessService.findCurrentStateById(SEARCH_PROCESS_ID))
                .contains(new SearchProcessCurrentState(false, null, null));
    }

    @Test
    void findCurrentStateById_processWithCv_returnsCvId() {
        SearchProcess searchProcess = new SearchProcess(USER_ID, NAME, DESCRIPTION);
        searchProcess.assignConfiguration(11L);
        searchProcess.assignCv(21L);
        when(searchProcessRepository.findById(SEARCH_PROCESS_ID)).thenReturn(Optional.of(searchProcess));

        assertThat(searchProcessService.findCurrentStateById(SEARCH_PROCESS_ID))
                .contains(new SearchProcessCurrentState(true, 11L, 21L));
    }

    @Test
    void findCurrentStateById_processNotFound_returnsEmpty() {
        when(searchProcessRepository.findById(SEARCH_PROCESS_ID)).thenReturn(Optional.empty());

        assertThat(searchProcessService.findCurrentStateById(SEARCH_PROCESS_ID)).isEmpty();
    }

    // findActiveProcessIds

    @Test
    void findActiveProcessIds_activeProcesses_returnsIdsOfActiveStatusOnly() {
        when(searchProcessRepository.findIdsByStatusOrderById(SearchProcessStatus.ACTIVE))
                .thenReturn(List.of(3L, 5L));

        assertThat(searchProcessService.findActiveProcessIds()).containsExactly(3L, 5L);
    }

    private SearchProcess givenOwnProcess() {
        return givenOwnProcess(new SearchProcess(USER_ID, NAME, DESCRIPTION));
    }

    private SearchProcess givenOwnProcess(SearchProcess searchProcess) {
        when(searchProcessRepository.findByPublicIdAndUserId(searchProcess.getPublicId(), USER_ID))
                .thenReturn(Optional.of(searchProcess));
        return searchProcess;
    }

    private UUID givenProcessNotFound() {
        UUID publicId = UUID.randomUUID();
        when(searchProcessRepository.findByPublicIdAndUserId(publicId, USER_ID)).thenReturn(Optional.empty());
        return publicId;
    }

    // The configuration lookup is scoped to the process's internal id, which only the database assigns.
    private SearchProcess persistedSearchProcess() {
        SearchProcess searchProcess = new SearchProcess(USER_ID, NAME, DESCRIPTION);
        ReflectionTestUtils.setField(searchProcess, "id", SEARCH_PROCESS_ID);
        return searchProcess;
    }

    private SearchProcess captureSavedSearchProcess() {
        ArgumentCaptor<SearchProcess> captor = ArgumentCaptor.forClass(SearchProcess.class);
        verify(searchProcessRepository).save(captor.capture());
        return captor.getValue();
    }
}
