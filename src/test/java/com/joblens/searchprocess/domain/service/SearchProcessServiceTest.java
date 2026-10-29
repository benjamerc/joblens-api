package com.joblens.searchprocess.domain.service;

import com.joblens.authentication.api.AuthenticatedUser;
import com.joblens.configuration.api.ConfigurationApi;
import com.joblens.cv.api.CvApi;
import com.joblens.searchprocess.domain.entity.SearchProcess;
import com.joblens.searchprocess.domain.entity.SearchProcessStatus;
import com.joblens.searchprocess.domain.exception.ConfigurationToAssignNotFoundException;
import com.joblens.searchprocess.domain.exception.CvToAssignNotFoundException;
import com.joblens.searchprocess.domain.exception.SearchProcessNotFoundException;
import com.joblens.searchprocess.domain.repository.SearchProcessRepository;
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
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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

    private SearchProcessService searchProcessService;

    @BeforeEach
    void setUp() {
        searchProcessService = new SearchProcessService(searchProcessRepository, cvApi, configurationApi);
    }

    // create

    @Test
    void create_validValues_savesActiveProcessForUserAndReturnsResponse() {
        when(searchProcessRepository.save(any(SearchProcess.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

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
        when(searchProcessRepository.save(any(SearchProcess.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        searchProcessService.create(AUTHENTICATED_USER, "  Backend jobs  ", DESCRIPTION);

        assertThat(captureSavedSearchProcess().getName()).isEqualTo("Backend jobs");
    }

    @Test
    void create_descriptionWithSurroundingSpaces_savesTrimmedDescription() {
        when(searchProcessRepository.save(any(SearchProcess.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        searchProcessService.create(AUTHENTICATED_USER, NAME, "  text  ");

        assertThat(captureSavedSearchProcess().getDescription()).isEqualTo("text");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void create_nullOrBlankDescription_savesNullDescription(String description) {
        when(searchProcessRepository.save(any(SearchProcess.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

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
        SearchProcess searchProcess = new SearchProcess(USER_ID, NAME, DESCRIPTION);
        searchProcess.pause();
        ReflectionTestUtils.setField(searchProcess, "createdAt", CREATED_AT);
        ReflectionTestUtils.setField(searchProcess, "updatedAt", UPDATED_AT);
        when(searchProcessRepository.findByPublicIdAndUserId(searchProcess.getPublicId(), USER_ID))
                .thenReturn(Optional.of(searchProcess));

        SearchProcessResponse response = searchProcessService.get(AUTHENTICATED_USER, searchProcess.getPublicId());

        assertThat(response).isEqualTo(new SearchProcessResponse(searchProcess.getPublicId(), NAME, DESCRIPTION,
                SearchProcessStatus.PAUSED, null, null, CREATED_AT, UPDATED_AT));
        verify(searchProcessRepository).findByPublicIdAndUserId(searchProcess.getPublicId(), USER_ID);
    }

    @Test
    void get_processWithCv_returnsCvPublicId() {
        SearchProcess searchProcess = new SearchProcess(USER_ID, NAME, DESCRIPTION);
        searchProcess.assignCv(7L);
        UUID cvPublicId = UUID.randomUUID();
        when(searchProcessRepository.findByPublicIdAndUserId(searchProcess.getPublicId(), USER_ID))
                .thenReturn(Optional.of(searchProcess));
        when(cvApi.findPublicIdById(7L)).thenReturn(Optional.of(cvPublicId));

        SearchProcessResponse response = searchProcessService.get(AUTHENTICATED_USER, searchProcess.getPublicId());

        assertThat(response.cvPublicId()).isEqualTo(cvPublicId);
        verify(cvApi).findPublicIdById(7L);
    }

    @Test
    void get_processWithoutCv_returnsNullCvPublicIdWithoutCallingCvApi() {
        SearchProcess searchProcess = new SearchProcess(USER_ID, NAME, DESCRIPTION);
        when(searchProcessRepository.findByPublicIdAndUserId(searchProcess.getPublicId(), USER_ID))
                .thenReturn(Optional.of(searchProcess));

        SearchProcessResponse response = searchProcessService.get(AUTHENTICATED_USER, searchProcess.getPublicId());

        assertThat(response.cvPublicId()).isNull();
        verifyNoInteractions(cvApi);
    }

    @Test
    void get_processWithCurrentConfiguration_returnsCurrentConfigurationPublicId() {
        SearchProcess searchProcess = new SearchProcess(USER_ID, NAME, DESCRIPTION);
        searchProcess.assignConfiguration(11L);
        UUID configurationPublicId = UUID.randomUUID();
        when(searchProcessRepository.findByPublicIdAndUserId(searchProcess.getPublicId(), USER_ID))
                .thenReturn(Optional.of(searchProcess));
        when(configurationApi.findPublicIdById(11L)).thenReturn(Optional.of(configurationPublicId));

        SearchProcessResponse response = searchProcessService.get(AUTHENTICATED_USER, searchProcess.getPublicId());

        assertThat(response.currentConfigurationPublicId()).isEqualTo(configurationPublicId);
        verify(configurationApi).findPublicIdById(11L);
    }

    @Test
    void get_processWithoutCurrentConfiguration_returnsNullCurrentConfigurationPublicIdWithoutCallingConfigurationApi() {
        SearchProcess searchProcess = new SearchProcess(USER_ID, NAME, DESCRIPTION);
        when(searchProcessRepository.findByPublicIdAndUserId(searchProcess.getPublicId(), USER_ID))
                .thenReturn(Optional.of(searchProcess));

        SearchProcessResponse response = searchProcessService.get(AUTHENTICATED_USER, searchProcess.getPublicId());

        assertThat(response.currentConfigurationPublicId()).isNull();
        verifyNoInteractions(configurationApi);
    }

    // Also covers another user's process: the lookup is scoped to the authenticated user's id.
    @Test
    void get_processNotFoundForUser_throwsSearchProcessNotFoundException() {
        UUID publicId = UUID.randomUUID();
        when(searchProcessRepository.findByPublicIdAndUserId(publicId, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> searchProcessService.get(AUTHENTICATED_USER, publicId))
                .isInstanceOf(SearchProcessNotFoundException.class);
    }

    // update

    @Test
    void update_ownProcess_updatesNameAndDescriptionAndFlushes() {
        SearchProcess searchProcess = new SearchProcess(USER_ID, NAME, DESCRIPTION);
        when(searchProcessRepository.findByPublicIdAndUserId(searchProcess.getPublicId(), USER_ID))
                .thenReturn(Optional.of(searchProcess));

        SearchProcessResponse response = searchProcessService.update(AUTHENTICATED_USER, searchProcess.getPublicId(),
                "Frontend jobs", "React roles in Barcelona");

        assertThat(searchProcess.getName()).isEqualTo("Frontend jobs");
        assertThat(searchProcess.getDescription()).isEqualTo("React roles in Barcelona");
        assertThat(response.publicId()).isEqualTo(searchProcess.getPublicId());
        assertThat(response.name()).isEqualTo("Frontend jobs");
        assertThat(response.description()).isEqualTo("React roles in Barcelona");
        verify(searchProcessRepository).findByPublicIdAndUserId(searchProcess.getPublicId(), USER_ID);
        verify(searchProcessRepository).flush();
    }

    @Test
    void update_nullDescription_clearsDescription() {
        SearchProcess searchProcess = new SearchProcess(USER_ID, NAME, DESCRIPTION);
        when(searchProcessRepository.findByPublicIdAndUserId(searchProcess.getPublicId(), USER_ID))
                .thenReturn(Optional.of(searchProcess));

        SearchProcessResponse response = searchProcessService.update(AUTHENTICATED_USER, searchProcess.getPublicId(),
                NAME, null);

        assertThat(searchProcess.getDescription()).isNull();
        assertThat(response.description()).isNull();
    }

    @Test
    void update_ownProcess_keepsStatusCvAndConfigurationUnchanged() {
        SearchProcess searchProcess = new SearchProcess(USER_ID, NAME, DESCRIPTION);
        searchProcess.assignCv(7L);
        searchProcess.assignConfiguration(9L);
        when(searchProcessRepository.findByPublicIdAndUserId(searchProcess.getPublicId(), USER_ID))
                .thenReturn(Optional.of(searchProcess));

        searchProcessService.update(AUTHENTICATED_USER, searchProcess.getPublicId(), "Frontend jobs", null);

        assertThat(searchProcess.getStatus()).isEqualTo(SearchProcessStatus.ACTIVE);
        assertThat(searchProcess.getCvId()).isEqualTo(7L);
        assertThat(searchProcess.getCurrentConfigurationId()).isEqualTo(9L);
        assertThat(searchProcess.getUserId()).isEqualTo(USER_ID);
    }

    @Test
    void update_pausedProcess_updatesAndKeepsPausedStatus() {
        SearchProcess searchProcess = new SearchProcess(USER_ID, NAME, DESCRIPTION);
        searchProcess.pause();
        when(searchProcessRepository.findByPublicIdAndUserId(searchProcess.getPublicId(), USER_ID))
                .thenReturn(Optional.of(searchProcess));

        SearchProcessResponse response = searchProcessService.update(AUTHENTICATED_USER, searchProcess.getPublicId(),
                "Frontend jobs", DESCRIPTION);

        assertThat(response.name()).isEqualTo("Frontend jobs");
        assertThat(response.status()).isEqualTo(SearchProcessStatus.PAUSED);
    }

    // Also covers another user's process: the lookup is scoped to the authenticated user's id.
    @Test
    void update_processNotFoundForUser_throwsSearchProcessNotFoundException() {
        UUID publicId = UUID.randomUUID();
        when(searchProcessRepository.findByPublicIdAndUserId(publicId, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> searchProcessService.update(AUTHENTICATED_USER, publicId, NAME, DESCRIPTION))
                .isInstanceOf(SearchProcessNotFoundException.class);
        verify(searchProcessRepository, never()).flush();
    }

    // pause

    @Test
    void pause_activeProcess_returnsPausedResponseAndFlushes() {
        SearchProcess searchProcess = new SearchProcess(USER_ID, NAME, DESCRIPTION);
        when(searchProcessRepository.findByPublicIdAndUserId(searchProcess.getPublicId(), USER_ID))
                .thenReturn(Optional.of(searchProcess));

        SearchProcessResponse response = searchProcessService.pause(AUTHENTICATED_USER, searchProcess.getPublicId());

        assertThat(response.publicId()).isEqualTo(searchProcess.getPublicId());
        assertThat(response.status()).isEqualTo(SearchProcessStatus.PAUSED);
        verify(searchProcessRepository).findByPublicIdAndUserId(searchProcess.getPublicId(), USER_ID);
        verify(searchProcessRepository).flush();
    }

    @Test
    void pause_alreadyPausedProcess_returnsPausedResponse() {
        SearchProcess searchProcess = new SearchProcess(USER_ID, NAME, DESCRIPTION);
        searchProcess.pause();
        when(searchProcessRepository.findByPublicIdAndUserId(searchProcess.getPublicId(), USER_ID))
                .thenReturn(Optional.of(searchProcess));

        SearchProcessResponse response = searchProcessService.pause(AUTHENTICATED_USER, searchProcess.getPublicId());

        assertThat(response.status()).isEqualTo(SearchProcessStatus.PAUSED);
    }

    // Also covers another user's process: the lookup is scoped to the authenticated user's id.
    @Test
    void pause_processNotFoundForUser_throwsSearchProcessNotFoundException() {
        UUID publicId = UUID.randomUUID();
        when(searchProcessRepository.findByPublicIdAndUserId(publicId, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> searchProcessService.pause(AUTHENTICATED_USER, publicId))
                .isInstanceOf(SearchProcessNotFoundException.class);
        verify(searchProcessRepository, never()).flush();
    }

    // resume

    @Test
    void resume_pausedProcess_returnsActiveResponseAndFlushes() {
        SearchProcess searchProcess = new SearchProcess(USER_ID, NAME, DESCRIPTION);
        searchProcess.pause();
        when(searchProcessRepository.findByPublicIdAndUserId(searchProcess.getPublicId(), USER_ID))
                .thenReturn(Optional.of(searchProcess));

        SearchProcessResponse response = searchProcessService.resume(AUTHENTICATED_USER, searchProcess.getPublicId());

        assertThat(response.publicId()).isEqualTo(searchProcess.getPublicId());
        assertThat(response.status()).isEqualTo(SearchProcessStatus.ACTIVE);
        verify(searchProcessRepository).findByPublicIdAndUserId(searchProcess.getPublicId(), USER_ID);
        verify(searchProcessRepository).flush();
    }

    @Test
    void resume_alreadyActiveProcess_returnsActiveResponse() {
        SearchProcess searchProcess = new SearchProcess(USER_ID, NAME, DESCRIPTION);
        when(searchProcessRepository.findByPublicIdAndUserId(searchProcess.getPublicId(), USER_ID))
                .thenReturn(Optional.of(searchProcess));

        SearchProcessResponse response = searchProcessService.resume(AUTHENTICATED_USER, searchProcess.getPublicId());

        assertThat(response.status()).isEqualTo(SearchProcessStatus.ACTIVE);
    }

    // Also covers another user's process: the lookup is scoped to the authenticated user's id.
    @Test
    void resume_processNotFoundForUser_throwsSearchProcessNotFoundException() {
        UUID publicId = UUID.randomUUID();
        when(searchProcessRepository.findByPublicIdAndUserId(publicId, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> searchProcessService.resume(AUTHENTICATED_USER, publicId))
                .isInstanceOf(SearchProcessNotFoundException.class);
        verify(searchProcessRepository, never()).flush();
    }

    // assignCv

    @Test
    void assignCv_ownProcessAndOwnCv_assignsCvIdAndFlushes() {
        SearchProcess searchProcess = new SearchProcess(USER_ID, NAME, DESCRIPTION);
        UUID cvPublicId = UUID.randomUUID();
        when(searchProcessRepository.findByPublicIdAndUserId(searchProcess.getPublicId(), USER_ID))
                .thenReturn(Optional.of(searchProcess));
        when(cvApi.findOwnedCvIdByUser(cvPublicId, USER_ID)).thenReturn(Optional.of(7L));
        when(cvApi.findPublicIdById(7L)).thenReturn(Optional.of(cvPublicId));

        SearchProcessResponse response = searchProcessService.assignCv(AUTHENTICATED_USER,
                searchProcess.getPublicId(), cvPublicId);

        assertThat(searchProcess.getCvId()).isEqualTo(7L);
        assertThat(response.publicId()).isEqualTo(searchProcess.getPublicId());
        assertThat(response.cvPublicId()).isEqualTo(cvPublicId);
        verify(searchProcessRepository).findByPublicIdAndUserId(searchProcess.getPublicId(), USER_ID);
        verify(cvApi).findOwnedCvIdByUser(cvPublicId, USER_ID);
        verify(searchProcessRepository).flush();
    }

    @Test
    void assignCv_processWithCv_replacesCvId() {
        SearchProcess searchProcess = new SearchProcess(USER_ID, NAME, DESCRIPTION);
        searchProcess.assignCv(7L);
        UUID cvPublicId = UUID.randomUUID();
        when(searchProcessRepository.findByPublicIdAndUserId(searchProcess.getPublicId(), USER_ID))
                .thenReturn(Optional.of(searchProcess));
        when(cvApi.findOwnedCvIdByUser(cvPublicId, USER_ID)).thenReturn(Optional.of(8L));

        searchProcessService.assignCv(AUTHENTICATED_USER, searchProcess.getPublicId(), cvPublicId);

        assertThat(searchProcess.getCvId()).isEqualTo(8L);
    }

    // Also covers another user's process: the lookup is scoped to the authenticated user's id.
    @Test
    void assignCv_processNotFoundForUser_throwsSearchProcessNotFoundException() {
        UUID publicId = UUID.randomUUID();
        when(searchProcessRepository.findByPublicIdAndUserId(publicId, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> searchProcessService.assignCv(AUTHENTICATED_USER, publicId, UUID.randomUUID()))
                .isInstanceOf(SearchProcessNotFoundException.class);
        verifyNoInteractions(cvApi);
        verify(searchProcessRepository, never()).flush();
    }

    // Also covers another user's CV: the lookup is scoped to the authenticated user's id.
    @Test
    void assignCv_cvNotFoundForUser_throwsCvToAssignNotFoundExceptionAndKeepsCv() {
        SearchProcess searchProcess = new SearchProcess(USER_ID, NAME, DESCRIPTION);
        searchProcess.assignCv(7L);
        UUID cvPublicId = UUID.randomUUID();
        when(searchProcessRepository.findByPublicIdAndUserId(searchProcess.getPublicId(), USER_ID))
                .thenReturn(Optional.of(searchProcess));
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
        SearchProcess searchProcess = persistedSearchProcess();
        UUID configurationPublicId = UUID.randomUUID();
        when(searchProcessRepository.findByPublicIdAndUserId(searchProcess.getPublicId(), USER_ID))
                .thenReturn(Optional.of(searchProcess));
        when(configurationApi.findOwnedConfigurationIdBySearchProcess(configurationPublicId, SEARCH_PROCESS_ID))
                .thenReturn(Optional.of(11L));
        when(configurationApi.findPublicIdById(11L)).thenReturn(Optional.of(configurationPublicId));

        SearchProcessResponse response = searchProcessService.assignConfiguration(AUTHENTICATED_USER,
                searchProcess.getPublicId(), configurationPublicId);

        assertThat(searchProcess.getCurrentConfigurationId()).isEqualTo(11L);
        assertThat(response.publicId()).isEqualTo(searchProcess.getPublicId());
        assertThat(response.currentConfigurationPublicId()).isEqualTo(configurationPublicId);
        verify(searchProcessRepository).findByPublicIdAndUserId(searchProcess.getPublicId(), USER_ID);
        verify(configurationApi).findOwnedConfigurationIdBySearchProcess(configurationPublicId, SEARCH_PROCESS_ID);
        verify(searchProcessRepository).flush();
    }

    @Test
    void assignConfiguration_processWithConfiguration_replacesConfigurationId() {
        SearchProcess searchProcess = persistedSearchProcess();
        searchProcess.assignConfiguration(11L);
        UUID configurationPublicId = UUID.randomUUID();
        when(searchProcessRepository.findByPublicIdAndUserId(searchProcess.getPublicId(), USER_ID))
                .thenReturn(Optional.of(searchProcess));
        when(configurationApi.findOwnedConfigurationIdBySearchProcess(configurationPublicId, SEARCH_PROCESS_ID))
                .thenReturn(Optional.of(12L));

        searchProcessService.assignConfiguration(AUTHENTICATED_USER, searchProcess.getPublicId(),
                configurationPublicId);

        assertThat(searchProcess.getCurrentConfigurationId()).isEqualTo(12L);
    }

    // Also covers another user's process: the lookup is scoped to the authenticated user's id.
    @Test
    void assignConfiguration_processNotFoundForUser_throwsSearchProcessNotFoundException() {
        UUID publicId = UUID.randomUUID();
        when(searchProcessRepository.findByPublicIdAndUserId(publicId, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> searchProcessService.assignConfiguration(AUTHENTICATED_USER, publicId,
                UUID.randomUUID()))
                .isInstanceOf(SearchProcessNotFoundException.class);
        verifyNoInteractions(configurationApi);
        verify(searchProcessRepository, never()).flush();
    }

    // Also covers another process's configuration: the lookup is scoped to the search process's id.
    @Test
    void assignConfiguration_configurationNotFoundForProcess_throwsConfigurationToAssignNotFoundExceptionAndKeepsConfiguration() {
        SearchProcess searchProcess = persistedSearchProcess();
        searchProcess.assignConfiguration(11L);
        UUID configurationPublicId = UUID.randomUUID();
        when(searchProcessRepository.findByPublicIdAndUserId(searchProcess.getPublicId(), USER_ID))
                .thenReturn(Optional.of(searchProcess));
        when(configurationApi.findOwnedConfigurationIdBySearchProcess(configurationPublicId, SEARCH_PROCESS_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> searchProcessService.assignConfiguration(AUTHENTICATED_USER,
                searchProcess.getPublicId(), configurationPublicId))
                .isInstanceOf(ConfigurationToAssignNotFoundException.class);
        assertThat(searchProcess.getCurrentConfigurationId()).isEqualTo(11L);
        verify(searchProcessRepository, never()).flush();
    }

    // delete

    @Test
    void delete_ownProcess_clearsCurrentConfigurationFlushesAndDeletesConfigurationsThenProcess() {
        SearchProcess searchProcess = persistedSearchProcess();
        searchProcess.assignConfiguration(11L);
        when(searchProcessRepository.findByPublicIdAndUserId(searchProcess.getPublicId(), USER_ID))
                .thenReturn(Optional.of(searchProcess));
        // The current configuration must already be cleared when the flush runs.
        doAnswer(invocation -> {
            assertThat(searchProcess.getCurrentConfigurationId()).isNull();
            return null;
        }).when(searchProcessRepository).flush();

        searchProcessService.delete(AUTHENTICATED_USER, searchProcess.getPublicId());

        assertThat(searchProcess.getCurrentConfigurationId()).isNull();
        verify(searchProcessRepository).findByPublicIdAndUserId(searchProcess.getPublicId(), USER_ID);
        InOrder inOrder = inOrder(searchProcessRepository, configurationApi);
        inOrder.verify(searchProcessRepository).flush();
        inOrder.verify(configurationApi).deleteAllForSearchProcesses(List.of(SEARCH_PROCESS_ID));
        inOrder.verify(searchProcessRepository).delete(searchProcess);
    }

    // Also covers another user's process: the lookup is scoped to the authenticated user's id.
    @Test
    void delete_processNotFoundForUser_throwsSearchProcessNotFoundException() {
        UUID publicId = UUID.randomUUID();
        when(searchProcessRepository.findByPublicIdAndUserId(publicId, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> searchProcessService.delete(AUTHENTICATED_USER, publicId))
                .isInstanceOf(SearchProcessNotFoundException.class);
        verifyNoInteractions(configurationApi);
        verify(searchProcessRepository, never()).delete(any());
    }

    // deleteAllForUser

    @Test
    void deleteAllForUser_userWithProcesses_clearsCurrentConfigurationsDeletesConfigurationsThenProcesses() {
        List<Long> searchProcessIds = List.of(SEARCH_PROCESS_ID, 8L);
        when(searchProcessRepository.findIdsByUserId(USER_ID)).thenReturn(searchProcessIds);

        searchProcessService.deleteAllForUser(USER_ID);

        InOrder inOrder = inOrder(searchProcessRepository, configurationApi);
        inOrder.verify(searchProcessRepository).clearCurrentConfigurationByUserId(USER_ID);
        inOrder.verify(configurationApi).deleteAllForSearchProcesses(searchProcessIds);
        inOrder.verify(searchProcessRepository).deleteAllByUserId(USER_ID);
    }

    @Test
    void deleteAllForUser_userWithoutProcesses_runsSameStepsWithNoIds() {
        when(searchProcessRepository.findIdsByUserId(USER_ID)).thenReturn(List.of());

        searchProcessService.deleteAllForUser(USER_ID);

        InOrder inOrder = inOrder(searchProcessRepository, configurationApi);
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
        verify(searchProcessRepository).findIdByPublicIdAndUserId(publicId, USER_ID);
    }

    // Also covers another user's process: the lookup is scoped to the given user's id.
    @Test
    void findOwnedSearchProcessIdByUser_processNotFoundForUser_returnsEmpty() {
        UUID publicId = UUID.randomUUID();
        when(searchProcessRepository.findIdByPublicIdAndUserId(publicId, USER_ID)).thenReturn(Optional.empty());

        assertThat(searchProcessService.findOwnedSearchProcessIdByUser(publicId, USER_ID)).isEmpty();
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
