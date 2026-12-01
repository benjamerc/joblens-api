package com.joblens.cv.api;

import java.util.UUID;

/**
 * Lightweight reference to a CV, visible to other modules.
 */
public record CvReference(Long id, UUID publicId, String fileName) {
}
