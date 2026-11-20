package com.joblens.configuration.domain.service;

import com.joblens.configuration.api.ConfigurationCriteria;
import com.joblens.configuration.api.ConfigurationReference;
import com.joblens.configuration.api.ConfigurationWorkMode;
import com.joblens.configuration.domain.entity.Configuration;
import com.joblens.configuration.domain.entity.WorkMode;
import com.joblens.configuration.domain.repository.ConfigurationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConfigurationApiServiceTest {

    private static final long SEARCH_PROCESS_ID = 7L;

    @Mock
    private ConfigurationRepository configurationRepository;

    private ConfigurationApiService configurationApiService;

    @BeforeEach
    void setUp() {
        configurationApiService = new ConfigurationApiService(configurationRepository);
    }

    // deleteAllForSearchProcesses

    @Test
    void deleteAllForSearchProcesses_searchProcessIds_deletesTheirConfigurations() {
        List<Long> searchProcessIds = List.of(SEARCH_PROCESS_ID, 8L);

        configurationApiService.deleteAllForSearchProcesses(searchProcessIds);

        verify(configurationRepository).deleteAllBySearchProcessIds(searchProcessIds);
    }

    // findOwnedConfigurationIdBySearchProcess

    @Test
    void findOwnedConfigurationIdBySearchProcess_processConfiguration_returnsInternalId() {
        UUID publicId = UUID.randomUUID();
        when(configurationRepository.findIdByPublicIdAndSearchProcessId(publicId, SEARCH_PROCESS_ID))
                .thenReturn(Optional.of(11L));

        Optional<Long> configurationId =
                configurationApiService.findOwnedConfigurationIdBySearchProcess(publicId, SEARCH_PROCESS_ID);

        assertThat(configurationId).contains(11L);
    }

    // Also covers another process's configuration: the lookup is scoped to the given search process's id.
    @Test
    void findOwnedConfigurationIdBySearchProcess_configurationNotFoundForProcess_returnsEmpty() {
        UUID publicId = UUID.randomUUID();
        when(configurationRepository.findIdByPublicIdAndSearchProcessId(publicId, SEARCH_PROCESS_ID))
                .thenReturn(Optional.empty());

        assertThat(configurationApiService.findOwnedConfigurationIdBySearchProcess(publicId, SEARCH_PROCESS_ID))
                .isEmpty();
    }

    // findPublicIdById

    @Test
    void findPublicIdById_existingConfiguration_returnsPublicId() {
        UUID publicId = UUID.randomUUID();
        when(configurationRepository.findPublicIdById(11L)).thenReturn(Optional.of(publicId));

        assertThat(configurationApiService.findPublicIdById(11L)).contains(publicId);
    }

    @Test
    void findPublicIdById_configurationNotFound_returnsEmpty() {
        when(configurationRepository.findPublicIdById(11L)).thenReturn(Optional.empty());

        assertThat(configurationApiService.findPublicIdById(11L)).isEmpty();
    }

    // findReferencesByIds

    @Test
    void findReferencesByIds_existingConfigurations_returnsReferencesKeyedById() {
        ConfigurationReference java = new ConfigurationReference(11L, UUID.randomUUID(), "Java Madrid");
        ConfigurationReference kotlin = new ConfigurationReference(12L, UUID.randomUUID(), "Kotlin Madrid");
        when(configurationRepository.findReferencesByIds(List.of(11L, 12L))).thenReturn(List.of(java, kotlin));

        assertThat(configurationApiService.findReferencesByIds(List.of(11L, 12L)))
                .containsExactlyInAnyOrderEntriesOf(Map.of(11L, java, 12L, kotlin));
    }

    @Test
    void findReferencesByIds_emptyCollection_returnsEmptyMapWithoutQuerying() {
        assertThat(configurationApiService.findReferencesByIds(List.of())).isEmpty();

        verifyNoInteractions(configurationRepository);
    }

    // findCriteriaById

    @Test
    void findCriteriaById_configurationWithAllFields_returnsAllFieldsMapped() {
        Configuration configuration = new Configuration(SEARCH_PROCESS_ID, "Java Madrid", "Backend roles",
                "Java developer", "PHP, WordPress", "Java, Spring Boot", "3-5 years", "Madrid", WorkMode.HYBRID);
        when(configurationRepository.findById(11L)).thenReturn(Optional.of(configuration));

        assertThat(configurationApiService.findCriteriaById(11L)).contains(new ConfigurationCriteria(
                "Java developer", "Backend roles", "Java, Spring Boot", "PHP, WordPress", "3-5 years", "Madrid",
                ConfigurationWorkMode.HYBRID));
    }

    @Test
    void findCriteriaById_configurationWithOnlyJobPosition_returnsNullOptionalFields() {
        Configuration configuration = new Configuration(SEARCH_PROCESS_ID, "Java", null,
                "Java developer", null, null, null, null, null);
        when(configurationRepository.findById(11L)).thenReturn(Optional.of(configuration));

        assertThat(configurationApiService.findCriteriaById(11L)).contains(new ConfigurationCriteria(
                "Java developer", null, null, null, null, null, null));
    }

    @ParameterizedTest
    @EnumSource(WorkMode.class)
    void findCriteriaById_anyWorkMode_mapsToApiWorkModeWithSameName(WorkMode workMode) {
        Configuration configuration = new Configuration(SEARCH_PROCESS_ID, "Java", null,
                "Java developer", null, null, null, null, workMode);
        when(configurationRepository.findById(11L)).thenReturn(Optional.of(configuration));

        assertThat(configurationApiService.findCriteriaById(11L))
                .map(ConfigurationCriteria::workMode)
                .map(Enum::name)
                .contains(workMode.name());
    }

    @Test
    void findCriteriaById_configurationNotFound_returnsEmpty() {
        when(configurationRepository.findById(11L)).thenReturn(Optional.empty());

        assertThat(configurationApiService.findCriteriaById(11L)).isEmpty();
    }
}
