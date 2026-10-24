package com.joblens.cv.web.controller;

import com.joblens.authentication.api.AuthenticatedUser;
import com.joblens.cv.domain.service.CvFile;
import com.joblens.cv.domain.service.CvService;
import com.joblens.cv.web.dto.response.CvResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/cvs")
@RequiredArgsConstructor
public class CvController {

    private final CvService cvService;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<CvResponse> upload(@AuthenticationPrincipal AuthenticatedUser authenticatedUser,
                                             @RequestParam("file") MultipartFile file) {
        return ResponseEntity.status(HttpStatus.CREATED).body(cvService.upload(authenticatedUser, file));
    }

    @GetMapping
    public ResponseEntity<List<CvResponse>> list(@AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        return ResponseEntity.ok(cvService.list(authenticatedUser));
    }

    @GetMapping("/{publicId}")
    public ResponseEntity<InputStreamResource> getFile(@AuthenticationPrincipal AuthenticatedUser authenticatedUser,
                                                       @PathVariable UUID publicId) {
        CvFile download = cvService.getFile(authenticatedUser, publicId);
        ContentDisposition contentDisposition = ContentDisposition.inline()
                .filename(download.fileName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, contentDisposition.toString())
                .body(new InputStreamResource(download.content()));
    }
}
