package com.varun.voting.dto;

import com.varun.voting.model.Candidate;

/** Deliberately has no vote count: voters and admins must not see running totals. */
public record CandidateResponse(Long id, String name, String manifesto, String partyName, String partySymbol) {

    public static CandidateResponse from(Candidate c) {
        return new CandidateResponse(c.getId(), c.getCandidateName(), c.getManifesto(),
                c.getParty().getPartyName(), c.getParty().getSymbol());
    }
}
