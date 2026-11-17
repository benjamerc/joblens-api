package com.joblens.offer.infrastructure.getonboard;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GetOnBoardSearchMapperTest {

    private static final String JOB_POSITION = "Desarrollador Java";

    private final GetOnBoardSearchMapper mapper = new GetOnBoardSearchMapper();

    // remote

    @Test
    void toSearches_remoteWithCountry_returnsCountrySearchThenRemoteSearch() {
        assertThat(mapper.toSearches(JOB_POSITION, "Buenos Aires, Argentina", true)).containsExactly(
                new GetOnBoardSearch(JOB_POSITION, null, "ar"),
                new GetOnBoardSearch(JOB_POSITION, true, null));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = "Córdoba")
    void toSearches_remoteWithoutCountry_returnsOnlyRemoteSearch(String location) {
        assertThat(mapper.toSearches(JOB_POSITION, location, true))
                .containsExactly(new GetOnBoardSearch(JOB_POSITION, true, null));
    }

    // not remote

    @Test
    void toSearches_notRemoteWithCountry_returnsOnlyCountrySearch() {
        assertThat(mapper.toSearches(JOB_POSITION, "Santiago, Chile", false))
                .containsExactly(new GetOnBoardSearch(JOB_POSITION, null, "cl"));
    }

    @Test
    void toSearches_notRemoteWithoutCountry_returnsSearchWithOnlyQuery() {
        assertThat(mapper.toSearches(JOB_POSITION, "Santiago", false))
                .containsExactly(new GetOnBoardSearch(JOB_POSITION, null, null));
    }

    // query

    @Test
    void toSearches_jobPositionWithSurroundingSpaces_usesTrimmedQuery() {
        assertThat(mapper.toSearches("  Desarrollador Backend Java  ", "Madrid, España", false))
                .containsExactly(new GetOnBoardSearch("Desarrollador Backend Java", null, "es"));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void toSearches_nullOrBlankJobPosition_throwsIllegalArgumentException(String jobPosition) {
        assertThatThrownBy(() -> mapper.toSearches(jobPosition, "Buenos Aires, Argentina", true))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("query must not be blank");
    }
}
