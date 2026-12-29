package com.varun.voting.dto;

import java.util.List;

/** chainHead can be published when the election ends, so later tampering is detectable from outside. */
public record ElectionResultResponse(Long electionId, String title, long totalVotes, String chainHead,
                                     List<ConstituencyResult> constituencies) {

    /** Candidates are ordered by votes, highest first. */
    public record ConstituencyResult(Long constituencyId, String name, long totalVotes,
                                     List<CandidateResult> candidates) {
    }

    public record CandidateResult(Long candidateId, String name, String partyName, long votes) {
    }
}
