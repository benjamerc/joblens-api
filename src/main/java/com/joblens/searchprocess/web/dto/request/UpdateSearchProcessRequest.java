package com.joblens.searchprocess.web.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateSearchProcessRequest(
        @NotBlank @Size(max = 255) String name,
        @Size(max = 2000) String description
) {
}
