package com.joblens.configuration.domain.service;

import com.joblens.configuration.domain.repository.ConfigurationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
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
        verify(configurationRepository).findIdByPublicIdAndSearchProcessId(publicId, SEARCH_PROCESS_ID);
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
        verify(configurationRepository).findPublicIdById(11L);
    }

    @Test
    void findPublicIdById_configurationNotFound_returnsEmpty() {
        when(configurationRepository.findPublicIdById(11L)).thenReturn(Optional.empty());

        assertThat(configurationApiService.findPublicIdById(11L)).isEmpty();
    }
}
