package com.varun.voting.dto;

import com.varun.voting.model.Candidate;

import java.util.List;
import java.util.UUID;

/** Deliberately has no vote count: voters and admins must not see running totals. */
public record CandidateResponse(Long id, String name, UUID photoId, String manifesto, String biography,
                                PartyResponse party, ConstituencyResponse constituency,
                                List<CandidateTermDto> terms) {

    public static CandidateResponse from(Candidate c) {
        return new CandidateResponse(c.getId(), c.getCandidateName(), c.getPhotoId(), c.getManifesto(),
                c.getBiography(), PartyResponse.from(c.getParty()), ConstituencyResponse.from(c.getConstituency()),
                c.getTerms().stream().map(CandidateTermDto::from).toList());
    }
}
