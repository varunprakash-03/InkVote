package com.varun.voting.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record PartyRequest(
        @NotBlank @Size(max = 100) String partyName,
        @Size(max = 50) String symbol,
        @Size(max = 100) String leaderName,
        UUID symbolImageId) {
}
