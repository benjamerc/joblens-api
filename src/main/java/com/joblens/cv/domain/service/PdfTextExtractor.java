package com.joblens.cv.domain.service;

import com.joblens.cv.domain.exception.CvFileEncryptedException;
import com.joblens.cv.domain.exception.CvFileInvalidFormatException;
import com.joblens.cv.domain.exception.CvFilePageCountExceededException;
import com.joblens.cv.domain.exception.CvFileTextLengthExceededException;
import com.joblens.cv.domain.exception.CvFileWithoutTextException;
import com.joblens.cv.infrastructure.CvProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Slf4j
@Component
@RequiredArgsConstructor
public class PdfTextExtractor {

    private final CvProperties cvProperties;

    public String extract(byte[] bytes) {
        try (PDDocument document = Loader.loadPDF(bytes)) {
            if (document.getNumberOfPages() > cvProperties.maxPages()) {
                throw new CvFilePageCountExceededException();
            }
            String text = new PDFTextStripper().getText(document).strip();
            if (text.isEmpty()) {
                throw new CvFileWithoutTextException();
            }
            if (text.length() > cvProperties.maxTextLength()) {
                throw new CvFileTextLengthExceededException();
            }
            return text;
        } catch (InvalidPasswordException e) {
            throw new CvFileEncryptedException();
        } catch (IOException e) {
            log.warn("PDF could not be parsed", e);
            throw new CvFileInvalidFormatException("PDF could not be parsed");
        }
    }
}
