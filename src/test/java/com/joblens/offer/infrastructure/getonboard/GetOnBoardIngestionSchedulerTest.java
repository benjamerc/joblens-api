package com.joblens.offer.infrastructure.getonboard;

import com.joblens.offer.domain.exception.GetOnBoardClientException;
import com.joblens.searchprocess.api.SearchProcessApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GetOnBoardIngestionSchedulerTest {

    private static final IngestionSummary SUMMARY = new IngestionSummary(5, 3, 1, 1);

    @Mock
    private SearchProcessApi searchProcessApi;

    @Mock
    private GetOnBoardIngestionService ingestionService;

    private GetOnBoardIngestionScheduler scheduler;

    @BeforeEach
    void setUp() {
        scheduler = new GetOnBoardIngestionScheduler(searchProcessApi, ingestionService);
    }

    @Test
    void runCycle_threeActiveProcesses_runsEachInOrder() {
        when(searchProcessApi.findActiveProcessIds()).thenReturn(List.of(1L, 2L, 3L));
        when(ingestionService.run(anyLong())).thenReturn(SUMMARY);

        scheduler.runCycle();

        InOrder inOrder = inOrder(ingestionService);
        inOrder.verify(ingestionService).run(1L);
        inOrder.verify(ingestionService).run(2L);
        inOrder.verify(ingestionService).run(3L);
        inOrder.verifyNoMoreInteractions();
    }

    @Test
    void runCycle_secondProcessThrows_stillRunsThirdProcess() {
        when(searchProcessApi.findActiveProcessIds()).thenReturn(List.of(1L, 2L, 3L));
        when(ingestionService.run(1L)).thenReturn(SUMMARY);
        when(ingestionService.run(2L)).thenThrow(new GetOnBoardClientException("Get on Board unavailable"));
        when(ingestionService.run(3L)).thenReturn(SUMMARY);

        scheduler.runCycle();

        verify(ingestionService).run(3L);
    }

    @Test
    void runCycle_noActiveProcesses_runsNothing() {
        when(searchProcessApi.findActiveProcessIds()).thenReturn(List.of());

        scheduler.runCycle();

        verifyNoInteractions(ingestionService);
    }
}
