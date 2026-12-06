package com.joblens.cv.web.controller;

import com.joblens.authentication.api.AccessTokenAuthenticator;
import com.joblens.cv.domain.exception.CvFileEmptyException;
import com.joblens.cv.domain.exception.CvFileEncryptedException;
import com.joblens.cv.domain.exception.CvFileInvalidFormatException;
import com.joblens.cv.domain.exception.CvFileNameInvalidException;
import com.joblens.cv.domain.exception.CvFilePageCountExceededException;
import com.joblens.cv.domain.exception.CvFileSizeExceededException;
import com.joblens.cv.domain.exception.CvFileTextLengthExceededException;
import com.joblens.cv.domain.exception.CvFileWithoutTextException;
import com.joblens.cv.domain.exception.CvLimitExceededException;
import com.joblens.cv.domain.exception.CvNotFoundException;
import com.joblens.cv.domain.exception.CvReadException;
import com.joblens.cv.domain.exception.FileStorageException;
import com.joblens.cv.domain.service.CvFile;
import com.joblens.cv.domain.service.CvService;
import com.joblens.cv.web.dto.response.CvResponse;
import com.joblens.support.ImportWebSecurity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import static com.joblens.support.ApiErrorAssertions.expectError;
import static com.joblens.support.ApiErrorAssertions.expectUnauthorized;
import static com.joblens.support.TestAuth.ACCESS_TOKEN;
import static com.joblens.support.TestAuth.AUTHENTICATED_USER;
import static com.joblens.support.TestAuth.authenticated;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CvController.class)
@ImportWebSecurity
class CvControllerTest {

    private static final UUID CV_ID = UUID.fromString("9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d");
    private static final String FILE_NAME = "cv.pdf";
    private static final byte[] BYTES = "%PDF-1.7 content".getBytes(StandardCharsets.US_ASCII);
    private static final CvResponse CV_RESPONSE =
            new CvResponse(CV_ID, FILE_NAME, Instant.parse("2026-01-15T10:00:00Z"));

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CvService cvService;

    @MockitoBean
    private AccessTokenAuthenticator accessTokenAuthenticator;

    @BeforeEach
    void setUp() {
        when(accessTokenAuthenticator.authenticate(ACCESS_TOKEN)).thenReturn(Optional.of(AUTHENTICATED_USER));
    }

    // upload

    @Test
    void upload_validPdf_returns201WithCvAndPassesUserAndFile() throws Exception {
        when(cvService.upload(eq(AUTHENTICATED_USER), any())).thenReturn(CV_RESPONSE);

        upload()
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.publicId").value(CV_ID.toString()))
                .andExpect(jsonPath("$.fileName").value(FILE_NAME))
                .andExpect(jsonPath("$.createdAt").value("2026-01-15T10:00:00Z"));

        ArgumentCaptor<MultipartFile> file = ArgumentCaptor.forClass(MultipartFile.class);
        verify(cvService).upload(eq(AUTHENTICATED_USER), file.capture());
        assertThat(file.getValue().getOriginalFilename()).isEqualTo(FILE_NAME);
        assertThat(file.getValue().getBytes()).isEqualTo(BYTES);
    }

    @Test
    void upload_missingFilePart_returns400MissingRequestPart() throws Exception {
        expectError(mockMvc.perform(authenticated(multipart("/api/v1/cvs"))),
                400, "MISSING_REQUEST_PART", "Missing required request part", "/api/v1/cvs");

        verifyNoInteractions(cvService);
    }

    @Test
    void upload_nonMultipartRequest_returns415UnsupportedMediaType() throws Exception {
        expectError(mockMvc.perform(authenticated(post("/api/v1/cvs")).contentType(MediaType.APPLICATION_JSON).content("{}")),
                415, "UNSUPPORTED_MEDIA_TYPE", "Content type not supported", "/api/v1/cvs")
                .andExpect(header().string(HttpHeaders.ACCEPT, containsString(MediaType.MULTIPART_FORM_DATA_VALUE)));

        verifyNoInteractions(cvService);
    }

    // MockMvc doesn't enforce the multipart limits, so the exception Spring throws while parsing is simulated here.
    @Test
    void upload_maxUploadSizeExceeded_returns413CvFileSizeExceeded() throws Exception {
        when(cvService.upload(eq(AUTHENTICATED_USER), any()))
                .thenThrow(new MaxUploadSizeExceededException(4 * 1024 * 1024));

        expectError(upload(), 413, "CV_FILE_SIZE_EXCEEDED", "The CV file exceeds the maximum allowed size", "/api/v1/cvs");
    }

    @Test
    void upload_missingToken_returns401AccessTokenInvalid() throws Exception {
        expectUnauthorized(mockMvc.perform(multipart("/api/v1/cvs").file(pdfFile())), "/api/v1/cvs");

        verifyNoInteractions(cvService);
    }

    @ParameterizedTest
    @MethodSource("uploadErrors")
    void upload_serviceThrows_returnsMappedError(RuntimeException exception, int status, String code,
                                                 String message) throws Exception {
        when(cvService.upload(eq(AUTHENTICATED_USER), any())).thenThrow(exception);

        expectError(upload(), status, code, message, "/api/v1/cvs");
    }

    // Only the ErrorCode message is returned, never the exception detail.
    private static Stream<Arguments> uploadErrors() {
        return Stream.of(
                Arguments.of(new CvFileEmptyException(), 400, "CV_FILE_EMPTY", "The CV file is empty"),
                Arguments.of(new CvFileSizeExceededException(), 413, "CV_FILE_SIZE_EXCEEDED",
                        "The CV file exceeds the maximum allowed size"),
                Arguments.of(new CvFileNameInvalidException(), 400, "CV_FILE_NAME_INVALID",
                        "The CV file name is invalid"),
                Arguments.of(new CvFileInvalidFormatException("missing %PDF- signature"), 400,
                        "CV_FILE_INVALID_FORMAT", "The CV file must be a valid PDF"),
                Arguments.of(new CvFileEncryptedException(), 400, "CV_FILE_ENCRYPTED",
                        "The CV file is password-protected and cannot be read"),
                Arguments.of(new CvFileWithoutTextException(), 400, "CV_FILE_WITHOUT_TEXT",
                        "The CV file contains no extractable text"),
                Arguments.of(new CvFilePageCountExceededException(), 400, "CV_FILE_PAGE_COUNT_EXCEEDED",
                        "The CV file exceeds the maximum allowed number of pages"),
                Arguments.of(new CvFileTextLengthExceededException(), 400, "CV_FILE_TEXT_LENGTH_EXCEEDED",
                        "The text of the CV file exceeds the maximum allowed length"),
                Arguments.of(new CvLimitExceededException(), 409, "CV_LIMIT_EXCEEDED",
                        "You have reached the maximum number of CVs allowed"),
                Arguments.of(new CvReadException("Could not read uploaded file", new IOException("boom")), 500,
                        "INTERNAL_ERROR", "Internal server error. Please try again later"),
                Arguments.of(new FileStorageException("Could not store file"), 500,
                        "INTERNAL_ERROR", "Internal server error. Please try again later")
        );
    }

    // list

    @Test
    void list_severalCvs_returns200WithCvsInServiceOrder() throws Exception {
        UUID otherId = UUID.fromString("1b2c3d4e-5f6a-4b7c-8d9e-0f1a2b3c4d5e");
        when(cvService.list(AUTHENTICATED_USER)).thenReturn(List.of(CV_RESPONSE,
                new CvResponse(otherId, "other.pdf", Instant.parse("2026-01-10T08:00:00Z"))));

        mockMvc.perform(authenticated(get("/api/v1/cvs")))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].publicId").value(CV_ID.toString()))
                .andExpect(jsonPath("$[0].fileName").value(FILE_NAME))
                .andExpect(jsonPath("$[0].createdAt").value("2026-01-15T10:00:00Z"))
                .andExpect(jsonPath("$[1].publicId").value(otherId.toString()))
                .andExpect(jsonPath("$[1].fileName").value("other.pdf"));
    }

    @Test
    void list_noCvs_returns200WithEmptyArray() throws Exception {
        when(cvService.list(AUTHENTICATED_USER)).thenReturn(List.of());

        mockMvc.perform(authenticated(get("/api/v1/cvs")))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    void list_missingToken_returns401AccessTokenInvalid() throws Exception {
        expectUnauthorized(mockMvc.perform(get("/api/v1/cvs")), "/api/v1/cvs");

        verifyNoInteractions(cvService);
    }

    // getFile

    @Test
    void getFile_ownCv_returns200WithInlinePdfAndUtf8FileName() throws Exception {
        when(cvService.getFile(AUTHENTICATED_USER, CV_ID))
                .thenReturn(new CvFile("Currículum Ana Pérez.pdf", new ByteArrayInputStream(BYTES)));

        mockMvc.perform(authenticated(get("/api/v1/cvs/" + CV_ID)))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        "inline; filename=\"Curriculum Ana Perez.pdf\"; "
                                + "filename*=UTF-8''Curr%C3%ADculum%20Ana%20P%C3%A9rez.pdf"))
                .andExpect(content().bytes(BYTES));
    }

    @Test
    void getFile_invalidPublicId_returns400InvalidRequestParameter() throws Exception {
        expectError(mockMvc.perform(authenticated(get("/api/v1/cvs/not-a-uuid"))), 400, "INVALID_REQUEST_PARAMETER",
                "Invalid request parameter value", "/api/v1/cvs/not-a-uuid");

        verifyNoInteractions(cvService);
    }

    @Test
    void getFile_cvNotFound_returns404CvNotFound() throws Exception {
        when(cvService.getFile(AUTHENTICATED_USER, CV_ID)).thenThrow(new CvNotFoundException());

        expectError(mockMvc.perform(authenticated(get("/api/v1/cvs/" + CV_ID))), 404, "CV_NOT_FOUND",
                "CV not found", "/api/v1/cvs/" + CV_ID);
    }

    @Test
    void getFile_cvNotFoundWithAcceptPdf_returns404JsonCvNotFound() throws Exception {
        when(cvService.getFile(AUTHENTICATED_USER, CV_ID)).thenThrow(new CvNotFoundException());

        expectError(mockMvc.perform(authenticated(get("/api/v1/cvs/" + CV_ID).accept(MediaType.APPLICATION_PDF))),
                404, "CV_NOT_FOUND", "CV not found", "/api/v1/cvs/" + CV_ID)
                .andExpect(content().contentType(MediaType.APPLICATION_JSON));
    }

    @Test
    void getFile_invalidPublicIdWithAcceptPdf_returns400JsonInvalidRequestParameter() throws Exception {
        expectError(mockMvc.perform(authenticated(get("/api/v1/cvs/not-a-uuid").accept(MediaType.APPLICATION_PDF))),
                400, "INVALID_REQUEST_PARAMETER", "Invalid request parameter value", "/api/v1/cvs/not-a-uuid")
                .andExpect(content().contentType(MediaType.APPLICATION_JSON));

        verifyNoInteractions(cvService);
    }

    @Test
    void getFile_missingToken_returns401AccessTokenInvalid() throws Exception {
        expectUnauthorized(mockMvc.perform(get("/api/v1/cvs/" + CV_ID)), "/api/v1/cvs/" + CV_ID);

        verifyNoInteractions(cvService);
    }

    private static MockMultipartFile pdfFile() {
        return new MockMultipartFile("file", FILE_NAME, MediaType.APPLICATION_PDF_VALUE, BYTES);
    }

    private ResultActions upload() throws Exception {
        return mockMvc.perform(authenticated(multipart("/api/v1/cvs").file(pdfFile())));
    }
}
