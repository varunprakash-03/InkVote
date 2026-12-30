package com.varun.voting.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record VoterRollEntryRequest(
        @NotNull @Pattern(regexp = RegisterRequest.VOTER_ID, message = RegisterRequest.VOTER_ID_MESSAGE) String voterId,
        @NotBlank @Size(max = 100) String fullName,
        @NotNull Long constituencyId) {
}
