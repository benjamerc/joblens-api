package com.joblens.authentication.web.dto.request;

import com.joblens.authentication.web.validation.MaxUtf8Bytes;
import jakarta.validation.constraints.NotBlank;

public record DeleteAccountRequest(
        @NotBlank @MaxUtf8Bytes(72) String password
) {
}
