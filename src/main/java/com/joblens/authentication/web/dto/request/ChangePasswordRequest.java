package com.joblens.authentication.web.dto.request;

import com.joblens.authentication.web.validation.MaxUtf8Bytes;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChangePasswordRequest(
        @NotBlank @MaxUtf8Bytes(72) String currentPassword,
        @NotBlank @Size(min = 8, message = "size must be at least {min}") @MaxUtf8Bytes(72) String newPassword
) {
}
