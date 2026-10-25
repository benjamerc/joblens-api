package com.joblens.cv.domain.service;

import com.joblens.cv.domain.exception.CvFileEncryptedException;
import com.joblens.cv.domain.exception.CvFileInvalidFormatException;
import com.joblens.cv.domain.exception.CvFilePageCountExceededException;
import com.joblens.cv.domain.exception.CvFileTextLengthExceededException;
import com.joblens.cv.domain.exception.CvFileWithoutTextException;
import com.joblens.cv.infrastructure.CvProperties;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.springframework.util.unit.DataSize;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PdfTextExtractorTest {

    private static final int MAX_PAGES = 2;
    private static final int MAX_TEXT_LENGTH = 20;
    private static final String PARSE_ERROR = "PDF could not be parsed";

    private final PdfTextExtractor extractor =
            new PdfTextExtractor(new CvProperties(DataSize.ofMegabytes(1), MAX_PAGES, MAX_TEXT_LENGTH, 3));

    // valid PDF

    @Test
    void extract_singlePageWithText_returnsStrippedText() {
        assertThat(extractor.extract(pdf("  Jane Doe  "))).isEqualTo("Jane Doe");
    }

    @Test
    void extract_pageCountAtLimit_returnsText() {
        assertThat(extractor.extract(pdf("Jane Doe", null))).isEqualTo("Jane Doe");
    }

    @Test
    void extract_textLengthAtLimit_returnsText() {
        String text = "a".repeat(MAX_TEXT_LENGTH);

        assertThat(extractor.extract(pdf(text))).isEqualTo(text);
    }

    // limits

    @Test
    void extract_pageCountOverLimit_throwsCvFilePageCountExceededException() {
        assertThatThrownBy(() -> extractor.extract(pdf("Jane Doe", null, null)))
                .isInstanceOf(CvFilePageCountExceededException.class);
    }

    @Test
    void extract_textLengthOverLimit_throwsCvFileTextLengthExceededException() {
        assertThatThrownBy(() -> extractor.extract(pdf("a".repeat(MAX_TEXT_LENGTH + 1))))
                .isInstanceOf(CvFileTextLengthExceededException.class);
    }

    // no text

    @Test
    void extract_blankPage_throwsCvFileWithoutTextException() {
        assertThatThrownBy(() -> extractor.extract(pdf((String) null)))
                .isInstanceOf(CvFileWithoutTextException.class);
    }

    @Test
    void extract_whitespaceOnlyText_throwsCvFileWithoutTextException() {
        assertThatThrownBy(() -> extractor.extract(pdf("     ")))
                .isInstanceOf(CvFileWithoutTextException.class);
    }

    // order of checks

    @Test
    void extract_pageCountOverLimitAndNoText_throwsCvFilePageCountExceededException() {
        assertThatThrownBy(() -> extractor.extract(pdf(null, null, null)))
                .isInstanceOf(CvFilePageCountExceededException.class);
    }

    // unreadable PDF

    @Test
    void extract_userPasswordProtectedPdf_throwsCvFileEncryptedException() {
        assertThatThrownBy(() -> extractor.extract(encryptedPdf("Jane Doe")))
                .isInstanceOf(CvFileEncryptedException.class);
    }

    @Test
    void extract_notAPdf_throwsCvFileInvalidFormatException() {
        assertThatThrownBy(() -> extractor.extract("not a pdf".getBytes(StandardCharsets.US_ASCII)))
                .isInstanceOf(CvFileInvalidFormatException.class)
                .hasMessage(PARSE_ERROR);
    }

    @Test
    void extract_truncatedPdf_throwsCvFileInvalidFormatException() {
        byte[] truncated = Arrays.copyOf(pdf("Jane Doe"), 20);

        assertThatThrownBy(() -> extractor.extract(truncated))
                .isInstanceOf(CvFileInvalidFormatException.class)
                .hasMessage(PARSE_ERROR);
    }

    @Test
    void extract_emptyBytes_throwsCvFileInvalidFormatException() {
        assertThatThrownBy(() -> extractor.extract(new byte[0]))
                .isInstanceOf(CvFileInvalidFormatException.class)
                .hasMessage(PARSE_ERROR);
    }

    // A null entry adds a blank page.
    private static byte[] pdf(String... pageTexts) {
        try (PDDocument document = document(pageTexts)) {
            return toBytes(document);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // The user password is required to open the file, so loading it without one fails.
    private static byte[] encryptedPdf(String text) {
        try (PDDocument document = document(text)) {
            StandardProtectionPolicy policy = new StandardProtectionPolicy("owner", "user", new AccessPermission());
            policy.setEncryptionKeyLength(128);
            document.protect(policy);
            return toBytes(document);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static PDDocument document(String... pageTexts) throws IOException {
        PDDocument document = new PDDocument();
        PDType1Font font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        for (String text : pageTexts) {
            PDPage page = new PDPage();
            document.addPage(page);
            if (text != null) {
                try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                    content.beginText();
                    content.setFont(font, 12);
                    content.newLineAtOffset(50, 700);
                    content.showText(text);
                    content.endText();
                }
            }
        }
        return document;
    }

    private static byte[] toBytes(PDDocument document) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        document.save(out);
        return out.toByteArray();
    }
}
