package com.varun.voting.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.util.List;

/** All custom settings. A missing or weak secret stops the application from starting. */
@Validated
@ConfigurationProperties("app")
public record AppProperties(
        @NotNull @Valid Jwt jwt,
        @NotNull @Valid Admin admin,
        @NotNull @Valid Ballot ballot,
        @NotNull @Valid Face face,
        @NotNull @Valid Ai ai,
        @NotNull @Valid Cors cors) {

    public record Jwt(@NotBlank @Size(min = 32) String secret, @NotNull Duration ttl) {
    }

    public record Admin(@NotBlank String voterId, @NotBlank @Size(min = 12, max = 72) String password) {
    }

    public record Ballot(@NotBlank @Size(min = 32) String hmacKey) {
    }

    public record Face(@NotNull Duration verificationTtl, @NotNull Duration challengeTtl,
                       @Min(1) int maxFailedAttempts, @NotNull Duration lockDuration) {
    }

    public record Ai(@NotBlank String baseUrl, @NotNull Duration connectTimeout, @NotNull Duration readTimeout) {
    }

    public record Cors(@NotEmpty List<String> allowedOrigins) {
    }

    /** Records print every field by default, which would put the secrets in any log line. */
    @Override
    public String toString() {
        return "AppProperties[secrets hidden]";
    }
}
