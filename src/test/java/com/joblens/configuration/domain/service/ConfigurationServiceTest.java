package com.joblens.configuration.domain.service;

import com.joblens.authentication.api.AuthenticatedUser;
import com.joblens.configuration.domain.entity.Configuration;
import com.joblens.configuration.domain.entity.WorkMode;
import com.joblens.configuration.domain.exception.ConfigurationNotFoundException;
import com.joblens.configuration.domain.exception.SearchProcessForConfigurationNotFoundException;
import com.joblens.configuration.domain.repository.ConfigurationRepository;
import com.joblens.configuration.web.dto.response.ConfigurationResponse;
import com.joblens.searchprocess.api.SearchProcessApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConfigurationServiceTest {

    private static final long USER_ID = 42L;
    private static final long SEARCH_PROCESS_ID = 7L;
    private static final AuthenticatedUser AUTHENTICATED_USER = new AuthenticatedUser(USER_ID, UUID.randomUUID());
    private static final UUID SEARCH_PROCESS_PUBLIC_ID = UUID.randomUUID();
    private static final UUID CONFIGURATION_PUBLIC_ID = UUID.randomUUID();
    private static final String NAME = "Java Madrid";
    private static final String DESCRIPTION = "Senior backend roles";
    private static final String JOB_POSITION = "Backend developer";
    private static final String EXCLUDED_KEYWORDS = "PHP, consultancy";
    private static final String TECHNOLOGIES = "Java, Spring Boot, PostgreSQL";
    private static final String EXPERIENCE = "3-5 years";
    private static final String LOCATION = "Madrid";
    private static final Instant CREATED_AT = Instant.parse("2026-01-15T10:00:00Z");

    @Mock
    private ConfigurationRepository configurationRepository;

    @Mock
    private SearchProcessApi searchProcessApi;

    private ConfigurationService configurationService;

    @BeforeEach
    void setUp() {
        configurationService = new ConfigurationService(configurationRepository, searchProcessApi);
    }

    // create

    @Test
    void create_ownProcess_savesConfigurationForProcessAndReturnsResponse() {
        givenOwnProcess();
        when(configurationRepository.save(any(Configuration.class))).thenAnswer(invocation -> {
            Configuration configuration = invocation.getArgument(0);
            ReflectionTestUtils.setField(configuration, "createdAt", CREATED_AT);
            return configuration;
        });

        ConfigurationResponse response = configurationService.create(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID,
                NAME, DESCRIPTION, JOB_POSITION, EXCLUDED_KEYWORDS, TECHNOLOGIES, EXPERIENCE, LOCATION,
                WorkMode.REMOTE);

        Configuration saved = captureSavedConfiguration();
        assertThat(saved.getSearchProcessId()).isEqualTo(SEARCH_PROCESS_ID);
        assertThat(saved.getName()).isEqualTo(NAME);
        assertThat(saved.getDescription()).isEqualTo(DESCRIPTION);
        assertThat(saved.getJobPosition()).isEqualTo(JOB_POSITION);
        assertThat(saved.getExcludedKeywords()).isEqualTo(EXCLUDED_KEYWORDS);
        assertThat(saved.getTechnologies()).isEqualTo(TECHNOLOGIES);
        assertThat(saved.getExperience()).isEqualTo(EXPERIENCE);
        assertThat(saved.getLocation()).isEqualTo(LOCATION);
        assertThat(saved.getWorkMode()).isEqualTo(WorkMode.REMOTE);
        assertThat(response).isEqualTo(new ConfigurationResponse(saved.getPublicId(), NAME, DESCRIPTION,
                JOB_POSITION, EXCLUDED_KEYWORDS, TECHNOLOGIES, EXPERIENCE, LOCATION, WorkMode.REMOTE, CREATED_AT));
    }

    @Test
    void create_nameWithSurroundingSpaces_savesTrimmedName() {
        givenOwnProcessAndSaveReturnsArgument();

        createWith("  Java Madrid  ", JOB_POSITION, DESCRIPTION, WorkMode.REMOTE);

        assertThat(captureSavedConfiguration().getName()).isEqualTo("Java Madrid");
    }

    @Test
    void create_jobPositionWithSurroundingSpaces_savesTrimmedJobPosition() {
        givenOwnProcessAndSaveReturnsArgument();

        createWith(NAME, "  Backend developer  ", DESCRIPTION, WorkMode.REMOTE);

        assertThat(captureSavedConfiguration().getJobPosition()).isEqualTo("Backend developer");
    }

    @Test
    void create_optionalFieldsWithSurroundingSpaces_savesTrimmedOptionalFields() {
        givenOwnProcessAndSaveReturnsArgument();

        configurationService.create(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID, NAME, "  description  ",
                JOB_POSITION, "  keywords  ", "  technologies  ", "  experience  ", "  location  ", WorkMode.REMOTE);

        Configuration saved = captureSavedConfiguration();
        assertThat(saved.getDescription()).isEqualTo("description");
        assertThat(saved.getExcludedKeywords()).isEqualTo("keywords");
        assertThat(saved.getTechnologies()).isEqualTo("technologies");
        assertThat(saved.getExperience()).isEqualTo("experience");
        assertThat(saved.getLocation()).isEqualTo("location");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void create_nullOrBlankOptionalFields_savesNullOptionalFields(String value) {
        givenOwnProcessAndSaveReturnsArgument();

        ConfigurationResponse response = configurationService.create(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID,
                NAME, value, JOB_POSITION, value, value, value, value, WorkMode.REMOTE);

        Configuration saved = captureSavedConfiguration();
        assertThat(saved.getDescription()).isNull();
        assertThat(saved.getExcludedKeywords()).isNull();
        assertThat(saved.getTechnologies()).isNull();
        assertThat(saved.getExperience()).isNull();
        assertThat(saved.getLocation()).isNull();
        assertThat(response.description()).isNull();
        assertThat(response.excludedKeywords()).isNull();
        assertThat(response.technologies()).isNull();
        assertThat(response.experience()).isNull();
        assertThat(response.location()).isNull();
    }

    @Test
    void create_commaSeparatedFields_savesSameList() {
        givenOwnProcessAndSaveReturnsArgument();

        createWithCommaSeparatedFields("Java, Spring Boot, PostgreSQL");

        assertSavedCommaSeparatedFields("Java, Spring Boot, PostgreSQL");
    }

    @Test
    void create_commaSeparatedFieldsWithExtraSpaces_savesStrippedElementsJoinedWithCommaAndSpace() {
        givenOwnProcessAndSaveReturnsArgument();

        createWithCommaSeparatedFields("  Java ,Spring Boot  ,   PostgreSQL  ");

        assertSavedCommaSeparatedFields("Java, Spring Boot, PostgreSQL");
    }

    @Test
    void create_commaSeparatedFieldsWithEmptyElements_savesWithoutEmptyElements() {
        givenOwnProcessAndSaveReturnsArgument();

        createWithCommaSeparatedFields(",Java,, ,Python,");

        assertSavedCommaSeparatedFields("Java, Python");
    }

    @Test
    void create_commaSeparatedFieldsWithDuplicatesInDifferentCase_savesFirstOccurrencesInOriginalOrder() {
        givenOwnProcessAndSaveReturnsArgument();

        createWithCommaSeparatedFields("Java, spring boot, JAVA, Python, Spring Boot, java");

        assertSavedCommaSeparatedFields("Java, spring boot, Python");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   ", ",", " , ,, "})
    void create_commaSeparatedFieldsNullBlankOrOnlyCommas_savesNullFields(String value) {
        givenOwnProcessAndSaveReturnsArgument();

        ConfigurationResponse response = createWithCommaSeparatedFields(value);

        assertSavedCommaSeparatedFields(null);
        assertThat(response.excludedKeywords()).isNull();
        assertThat(response.technologies()).isNull();
    }

    @Test
    void create_nullWorkMode_savesNullWorkMode() {
        givenOwnProcessAndSaveReturnsArgument();

        ConfigurationResponse response = createWith(NAME, JOB_POSITION, DESCRIPTION, null);

        assertThat(captureSavedConfiguration().getWorkMode()).isNull();
        assertThat(response.workMode()).isNull();
    }

    @Test
    void create_givenWorkMode_savesThatWorkMode() {
        givenOwnProcessAndSaveReturnsArgument();

        ConfigurationResponse response = createWith(NAME, JOB_POSITION, DESCRIPTION, WorkMode.HYBRID);

        assertThat(captureSavedConfiguration().getWorkMode()).isEqualTo(WorkMode.HYBRID);
        assertThat(response.workMode()).isEqualTo(WorkMode.HYBRID);
    }

    // Also covers another user's process: the lookup is scoped to the authenticated user's id.
    @Test
    void create_processNotFoundForUser_throwsSearchProcessForConfigurationNotFoundException() {
        givenProcessNotFound();

        assertThatThrownBy(() -> createWith(NAME, JOB_POSITION, DESCRIPTION, WorkMode.REMOTE))
                .isInstanceOf(SearchProcessForConfigurationNotFoundException.class);
        verify(configurationRepository, never()).save(any());
    }

    // list

    @Test
    void list_severalConfigurations_returnsResponsesInRepositoryOrder() {
        givenOwnProcess();
        Configuration newest = new Configuration(SEARCH_PROCESS_ID, NAME, DESCRIPTION, JOB_POSITION,
                EXCLUDED_KEYWORDS, TECHNOLOGIES, EXPERIENCE, LOCATION, WorkMode.REMOTE);
        Configuration oldest = new Configuration(SEARCH_PROCESS_ID, "React Madrid", null, "Frontend developer",
                null, null, null, null, null);
        ReflectionTestUtils.setField(newest, "createdAt", CREATED_AT);
        ReflectionTestUtils.setField(oldest, "createdAt", Instant.parse("2026-01-10T08:00:00Z"));
        when(configurationRepository.findBySearchProcessIdOrderByCreatedAtDesc(SEARCH_PROCESS_ID))
                .thenReturn(List.of(newest, oldest));

        List<ConfigurationResponse> responses = configurationService.list(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID);

        assertThat(responses).containsExactly(
                new ConfigurationResponse(newest.getPublicId(), NAME, DESCRIPTION, JOB_POSITION, EXCLUDED_KEYWORDS,
                        TECHNOLOGIES, EXPERIENCE, LOCATION, WorkMode.REMOTE, CREATED_AT),
                new ConfigurationResponse(oldest.getPublicId(), "React Madrid", null, "Frontend developer", null,
                        null, null, null, null, Instant.parse("2026-01-10T08:00:00Z")));
    }

    @Test
    void list_noConfigurations_returnsEmptyList() {
        givenOwnProcess();
        when(configurationRepository.findBySearchProcessIdOrderByCreatedAtDesc(SEARCH_PROCESS_ID))
                .thenReturn(List.of());

        assertThat(configurationService.list(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID)).isEmpty();
    }

    // Also covers another user's process: the lookup is scoped to the authenticated user's id.
    @Test
    void list_processNotFoundForUser_throwsSearchProcessForConfigurationNotFoundException() {
        givenProcessNotFound();

        assertThatThrownBy(() -> configurationService.list(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID))
                .isInstanceOf(SearchProcessForConfigurationNotFoundException.class);
        verifyNoInteractions(configurationRepository);
    }

    // get

    @Test
    void get_ownProcessConfiguration_returnsResponseWithAllFieldsMapped() {
        givenOwnProcess();
        Configuration configuration = new Configuration(SEARCH_PROCESS_ID, NAME, DESCRIPTION, JOB_POSITION,
                EXCLUDED_KEYWORDS, TECHNOLOGIES, EXPERIENCE, LOCATION, WorkMode.REMOTE);
        ReflectionTestUtils.setField(configuration, "createdAt", CREATED_AT);
        when(configurationRepository.findByPublicIdAndSearchProcessId(configuration.getPublicId(), SEARCH_PROCESS_ID))
                .thenReturn(Optional.of(configuration));

        ConfigurationResponse response = configurationService.get(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID,
                configuration.getPublicId());

        assertThat(response).isEqualTo(new ConfigurationResponse(configuration.getPublicId(), NAME, DESCRIPTION,
                JOB_POSITION, EXCLUDED_KEYWORDS, TECHNOLOGIES, EXPERIENCE, LOCATION, WorkMode.REMOTE, CREATED_AT));
    }

    // Also covers another user's process: the lookup is scoped to the authenticated user's id.
    @Test
    void get_processNotFoundForUser_throwsSearchProcessForConfigurationNotFoundException() {
        givenProcessNotFound();

        assertThatThrownBy(() -> configurationService.get(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID,
                CONFIGURATION_PUBLIC_ID))
                .isInstanceOf(SearchProcessForConfigurationNotFoundException.class);
        verifyNoInteractions(configurationRepository);
    }

    // Also covers another process's configuration: the lookup is scoped to the search process's id.
    @Test
    void get_configurationNotFoundForProcess_throwsConfigurationNotFoundException() {
        givenOwnProcess();
        when(configurationRepository.findByPublicIdAndSearchProcessId(CONFIGURATION_PUBLIC_ID, SEARCH_PROCESS_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> configurationService.get(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID,
                CONFIGURATION_PUBLIC_ID))
                .isInstanceOf(ConfigurationNotFoundException.class);
    }

    private void givenOwnProcess() {
        when(searchProcessApi.findOwnedSearchProcessIdByUser(SEARCH_PROCESS_PUBLIC_ID, USER_ID))
                .thenReturn(Optional.of(SEARCH_PROCESS_ID));
    }

    private void givenProcessNotFound() {
        when(searchProcessApi.findOwnedSearchProcessIdByUser(SEARCH_PROCESS_PUBLIC_ID, USER_ID))
                .thenReturn(Optional.empty());
    }

    private void givenOwnProcessAndSaveReturnsArgument() {
        givenOwnProcess();
        when(configurationRepository.save(any(Configuration.class))).thenAnswer(returnsFirstArg());
    }

    private ConfigurationResponse createWith(String name, String jobPosition, String description, WorkMode workMode) {
        return configurationService.create(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID, name, description,
                jobPosition, EXCLUDED_KEYWORDS, TECHNOLOGIES, EXPERIENCE, LOCATION, workMode);
    }

    private ConfigurationResponse createWithCommaSeparatedFields(String value) {
        return configurationService.create(AUTHENTICATED_USER, SEARCH_PROCESS_PUBLIC_ID, NAME, DESCRIPTION,
                JOB_POSITION, value, value, EXPERIENCE, LOCATION, WorkMode.REMOTE);
    }

    private void assertSavedCommaSeparatedFields(String expected) {
        Configuration saved = captureSavedConfiguration();
        assertThat(saved.getExcludedKeywords()).isEqualTo(expected);
        assertThat(saved.getTechnologies()).isEqualTo(expected);
    }

    private Configuration captureSavedConfiguration() {
        ArgumentCaptor<Configuration> captor = ArgumentCaptor.forClass(Configuration.class);
        verify(configurationRepository).save(captor.capture());
        return captor.getValue();
    }
}
