package com.varun.voting.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CandidateRequest(
        @NotBlank @Size(max = 100) String name,
        @Size(max = 1000) String manifesto,
        @NotNull Long partyId) {
}
