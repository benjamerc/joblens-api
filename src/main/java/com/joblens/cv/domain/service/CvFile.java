package com.joblens.cv.domain.service;

import java.io.InputStream;

public record CvFile(
        String fileName,
        InputStream content
) {
}
