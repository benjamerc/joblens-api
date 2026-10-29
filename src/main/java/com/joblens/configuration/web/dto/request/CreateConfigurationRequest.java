package com.joblens.configuration.web.dto.request;

import com.joblens.configuration.domain.entity.WorkMode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateConfigurationRequest(
        @NotBlank @Size(max = 255) String name,
        @Size(max = 2000) String description,
        @NotBlank @Size(max = 255) String jobPosition,
        @Size(max = 2000) String excludedKeywords,
        @Size(max = 2000) String technologies,
        @Size(max = 100) String experience,
        @Size(max = 255) String location,
        WorkMode workMode
) {
}
