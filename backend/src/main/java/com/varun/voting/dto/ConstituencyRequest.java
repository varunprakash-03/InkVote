package com.varun.voting.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ConstituencyRequest(@NotBlank @Size(max = 100) String state, @NotBlank @Size(max = 100) String name) {
}
