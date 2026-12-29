package com.varun.voting.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank @Size(max = 100) String fullName,
        @NotNull @Pattern(regexp = "[A-Za-z0-9_-]{4,30}",
                message = "must be 4 to 30 letters, digits, dashes or underscores") String voterId,
        // BCrypt ignores everything after 72 bytes.
        @NotNull @Size(min = 8, max = 72) String password,
        @NotNull Long constituencyId) {
}
