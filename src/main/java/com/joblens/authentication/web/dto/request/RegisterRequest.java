package com.joblens.authentication.web.dto.request;

import com.joblens.authentication.web.validation.MaxUtf8Bytes;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank @Email @Size(max = 255) String email,
        @NotBlank @Size(min = 8, message = "size must be at least {min}") @MaxUtf8Bytes(72) String password
) {
}
