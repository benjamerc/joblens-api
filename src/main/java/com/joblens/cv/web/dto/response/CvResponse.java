package com.joblens.cv.web.dto.response;

import java.time.Instant;
import java.util.UUID;

public record CvResponse(
        UUID publicId,
        String fileName,
        Instant createdAt
) {
}
