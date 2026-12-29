package com.varun.voting.dto;

import com.varun.voting.model.CandidateTerm;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public record CandidateRequest(
        @NotBlank @Size(max = 100) String name,
        @NotNull Long partyId,
        @NotNull Long constituencyId,
        UUID photoId,
        @Size(max = 5000) String manifesto,
        @Size(max = 3000) String biography,
        @Size(max = 10) List<@NotNull @Valid CandidateTermDto> terms) {

    public List<CandidateTerm> termModels() {
        return terms == null ? List.of() : terms.stream().map(CandidateTermDto::toModel).toList();
    }
}
