package com.joblens.analysis.domain.service;

import com.joblens.analysis.domain.repository.AnalysisRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class AnalysisApiServiceTest {

    private static final long SEARCH_PROCESS_ID = 7L;

    @Mock
    private AnalysisRepository analysisRepository;

    private AnalysisApiService analysisApiService;

    @BeforeEach
    void setUp() {
        analysisApiService = new AnalysisApiService(analysisRepository);
    }

    // deleteAllForSearchProcesses

    @Test
    void deleteAllForSearchProcesses_searchProcessIds_deletesTheirAnalyses() {
        List<Long> searchProcessIds = List.of(SEARCH_PROCESS_ID, 8L);

        analysisApiService.deleteAllForSearchProcesses(searchProcessIds);

        verify(analysisRepository).deleteAllBySearchProcessIds(searchProcessIds);
    }
}
