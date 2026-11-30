package com.joblens.offer.infrastructure.getonboard;

import com.joblens.offer.domain.exception.GetOnBoardClientException;
import com.joblens.searchprocess.api.SearchProcessActivated;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GetOnBoardIngestionListenerTest {

    private static final long SEARCH_PROCESS_ID = 3L;
    private static final long USER_ID = 42L;

    @Mock
    private GetOnBoardIngestionService ingestionService;

    private GetOnBoardIngestionListener listener;

    @BeforeEach
    void setUp() {
        listener = new GetOnBoardIngestionListener(ingestionService);
    }

    @Test
    void onSearchProcessActivated_event_runsImmediateIngestionForThatProcessAndUser() {
        listener.onSearchProcessActivated(new SearchProcessActivated(SEARCH_PROCESS_ID, USER_ID));

        verify(ingestionService).runImmediate(SEARCH_PROCESS_ID, USER_ID);
    }

    @Test
    void onSearchProcessActivated_ingestionThrows_doesNotPropagate() {
        when(ingestionService.runImmediate(SEARCH_PROCESS_ID, USER_ID))
                .thenThrow(new GetOnBoardClientException("Get on Board unavailable"));

        assertThatCode(() -> listener.onSearchProcessActivated(new SearchProcessActivated(SEARCH_PROCESS_ID, USER_ID)))
                .doesNotThrowAnyException();
    }
}
