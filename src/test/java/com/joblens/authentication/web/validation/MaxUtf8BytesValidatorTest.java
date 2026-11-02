package com.joblens.authentication.web.validation;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MaxUtf8BytesValidatorTest {

    private static final String MULTIBYTE_72_BYTES = "é".repeat(36);
    private static final String EMOJI = "😀";

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void validate_null_isValid() {
        assertThat(validator.validate(new Password(null))).isEmpty();
    }

    @Test
    void validate_72AsciiChars_isValid() {
        assertThat(validator.validate(new Password("a".repeat(72)))).isEmpty();
    }

    @Test
    void validate_72BytesOfMultibyteChars_isValid() {
        assertThat(validator.validate(new Password(MULTIBYTE_72_BYTES))).isEmpty();
    }

    @Test
    void validate_73BytesIn37Chars_returnsAtMostBytesViolation() {
        assertThat(validator.validate(new Password(MULTIBYTE_72_BYTES + "a")))
                .extracting(ConstraintViolation::getMessage)
                .containsExactly("must be at most 72 bytes");
    }

    @Test
    void validate_emojiSurrogatePairsOver72Bytes_returnsViolation() {
        // 19 emojis: 38 UTF-16 chars, 76 bytes
        assertThat(validator.validate(new Password(EMOJI.repeat(19)))).hasSize(1);
    }

    private record Password(@MaxUtf8Bytes(72) String value) {
    }
}
