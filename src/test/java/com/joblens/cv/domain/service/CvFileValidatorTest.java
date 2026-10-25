package com.joblens.cv.domain.service;

import com.joblens.cv.domain.exception.CvFileEmptyException;
import com.joblens.cv.domain.exception.CvFileInvalidFormatException;
import com.joblens.cv.domain.exception.CvFileNameInvalidException;
import com.joblens.cv.domain.exception.CvFileSizeExceededException;
import com.joblens.cv.infrastructure.CvProperties;
import org.junit.jupiter.api.Test;
import org.springframework.util.unit.DataSize;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CvFileValidatorTest {

    private static final int MAX_FILE_SIZE = 64;
    private static final String FILE_NAME = "cv.pdf";
    private static final String MISSING_SIGNATURE = "missing %PDF- signature";

    private final CvFileValidator validator =
            new CvFileValidator(new CvProperties(DataSize.ofBytes(MAX_FILE_SIZE), 5, 20_000, 3));

    // valid input

    @Test
    void validate_pdfExactlyAtSizeLimit_doesNotThrow() {
        assertThatCode(() -> validator.validate(FILE_NAME, pdfOfSize(MAX_FILE_SIZE))).doesNotThrowAnyException();
    }

    @Test
    void validate_fileNameAtMaxLength_doesNotThrow() {
        assertThatCode(() -> validator.validate("a".repeat(251) + ".pdf", pdfOfSize(16)))
                .doesNotThrowAnyException();
    }

    // empty / size

    @Test
    void validate_emptyBytes_throwsCvFileEmptyException() {
        assertThatThrownBy(() -> validator.validate(FILE_NAME, new byte[0]))
                .isInstanceOf(CvFileEmptyException.class);
    }

    @Test
    void validate_pdfOneByteOverSizeLimit_throwsCvFileSizeExceededException() {
        assertThatThrownBy(() -> validator.validate(FILE_NAME, pdfOfSize(MAX_FILE_SIZE + 1)))
                .isInstanceOf(CvFileSizeExceededException.class);
    }

    // file name

    @Test
    void validate_nullFileName_throwsCvFileNameInvalidException() {
        assertThatThrownBy(() -> validator.validate(null, pdfOfSize(16)))
                .isInstanceOf(CvFileNameInvalidException.class);
    }

    @Test
    void validate_blankFileName_throwsCvFileNameInvalidException() {
        assertThatThrownBy(() -> validator.validate("   ", pdfOfSize(16)))
                .isInstanceOf(CvFileNameInvalidException.class);
    }

    @Test
    void validate_fileNameOverMaxLength_throwsCvFileNameInvalidException() {
        assertThatThrownBy(() -> validator.validate("a".repeat(252) + ".pdf", pdfOfSize(16)))
                .isInstanceOf(CvFileNameInvalidException.class);
    }

    // PDF signature

    @Test
    void validate_signatureWithoutDash_throwsCvFileInvalidFormatException() {
        assertThatThrownBy(() -> validator.validate(FILE_NAME, ascii("%PDF1.7 content")))
                .isInstanceOf(CvFileInvalidFormatException.class)
                .hasMessage(MISSING_SIGNATURE);
    }

    @Test
    void validate_bytesShorterThanSignature_throwsCvFileInvalidFormatException() {
        assertThatThrownBy(() -> validator.validate(FILE_NAME, ascii("%PDF")))
                .isInstanceOf(CvFileInvalidFormatException.class)
                .hasMessage(MISSING_SIGNATURE);
    }

    @Test
    void validate_signatureNotAtStart_throwsCvFileInvalidFormatException() {
        assertThatThrownBy(() -> validator.validate(FILE_NAME, ascii(" %PDF-1.7 content")))
                .isInstanceOf(CvFileInvalidFormatException.class)
                .hasMessage(MISSING_SIGNATURE);
    }

    // order of checks

    @Test
    void validate_emptyBytesAndNullFileName_throwsCvFileEmptyException() {
        assertThatThrownBy(() -> validator.validate(null, new byte[0]))
                .isInstanceOf(CvFileEmptyException.class);
    }

    @Test
    void validate_oversizedNonPdfAndNullFileName_throwsCvFileSizeExceededException() {
        assertThatThrownBy(() -> validator.validate(null, new byte[MAX_FILE_SIZE + 1]))
                .isInstanceOf(CvFileSizeExceededException.class);
    }

    @Test
    void validate_nonPdfAndNullFileName_throwsCvFileNameInvalidException() {
        assertThatThrownBy(() -> validator.validate(null, ascii("not a pdf")))
                .isInstanceOf(CvFileNameInvalidException.class);
    }

    private static byte[] pdfOfSize(int size) {
        byte[] bytes = new byte[size];
        Arrays.fill(bytes, (byte) ' ');
        byte[] signature = ascii("%PDF-");
        System.arraycopy(signature, 0, bytes, 0, signature.length);
        return bytes;
    }

    private static byte[] ascii(String value) {
        return value.getBytes(StandardCharsets.US_ASCII);
    }
}
