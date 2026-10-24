package com.joblens.cv.domain.service;

import com.joblens.cv.domain.exception.CvFileEmptyException;
import com.joblens.cv.domain.exception.CvFileInvalidFormatException;
import com.joblens.cv.domain.exception.CvFileNameInvalidException;
import com.joblens.cv.domain.exception.CvFileSizeExceededException;
import com.joblens.cv.infrastructure.CvProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

@Component
@RequiredArgsConstructor
public class CvFileValidator {

    // Matches length = 255 of the file_name column in the Cv entity
    private static final int MAX_FILE_NAME_LENGTH = 255;
    private static final byte[] PDF_SIGNATURE = "%PDF-".getBytes(StandardCharsets.US_ASCII);

    private final CvProperties cvProperties;

    public void validate(String fileName, byte[] bytes) {
        if (bytes.length == 0) {
            throw new CvFileEmptyException();
        }
        if (bytes.length > cvProperties.maxFileSize().toBytes()) {
            throw new CvFileSizeExceededException();
        }
        if (fileName == null || fileName.isBlank() || fileName.length() > MAX_FILE_NAME_LENGTH) {
            throw new CvFileNameInvalidException();
        }
        if (!startsWithPdfSignature(bytes)) {
            throw new CvFileInvalidFormatException("missing %PDF- signature");
        }
    }

    private static boolean startsWithPdfSignature(byte[] bytes) {
        if (bytes.length < PDF_SIGNATURE.length) {
            return false;
        }
        for (int i = 0; i < PDF_SIGNATURE.length; i++) {
            if (bytes[i] != PDF_SIGNATURE[i]) {
                return false;
            }
        }
        return true;
    }
}
