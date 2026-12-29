package com.varun.voting.dto;

import jakarta.validation.constraints.NotBlank;

public record LoginRequest(@NotBlank String voterId, @NotBlank String password) {
}
