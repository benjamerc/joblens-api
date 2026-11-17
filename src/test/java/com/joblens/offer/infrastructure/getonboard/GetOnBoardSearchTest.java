package com.joblens.offer.infrastructure.getonboard;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GetOnBoardSearchTest {

    private static final String QUERY = "Desarrollador Java";

    // valid

    @Test
    void constructor_onlyQuery_isValid() {
        assertThatCode(() -> new GetOnBoardSearch(QUERY, null, null)).doesNotThrowAnyException();
    }

    @Test
    void constructor_queryAndRemote_isValid() {
        assertThatCode(() -> new GetOnBoardSearch(QUERY, true, null)).doesNotThrowAnyException();
    }

    @Test
    void constructor_queryAndCountryCode_isValid() {
        assertThatCode(() -> new GetOnBoardSearch(QUERY, null, "ar")).doesNotThrowAnyException();
    }

    @Test
    void constructor_remoteAndBlankCountryCode_isValid() {
        assertThatCode(() -> new GetOnBoardSearch(QUERY, true, "   ")).doesNotThrowAnyException();
    }

    // invalid

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void constructor_nullOrBlankQuery_throwsIllegalArgumentException(String query) {
        assertThatThrownBy(() -> new GetOnBoardSearch(query, null, "ar"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("query must not be blank");
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void constructor_remoteAndCountryCode_throwsIllegalArgumentException(boolean remote) {
        assertThatThrownBy(() -> new GetOnBoardSearch(QUERY, remote, "ar"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("remote and countryCode cannot both be set");
    }
}
