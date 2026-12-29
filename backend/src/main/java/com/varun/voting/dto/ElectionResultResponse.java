package com.varun.voting.dto;

import java.util.List;
import java.util.UUID;

/** chainHead can be published when the election ends, so later tampering is detectable from outside. */
public record ElectionResultResponse(Long electionId, String title, long totalVotes, String chainHead,
                                     List<ConstituencyResult> constituencies) {

    /** Candidates are ordered by votes, highest first. votersOnList is null for elections that ended before it was kept. */
    public record ConstituencyResult(Long constituencyId, String state, String name, long totalVotes, Long votersOnList,
                                     List<CandidateResult> candidates) {
    }

    public record CandidateResult(Long candidateId, String name, UUID photoId, String partyName, long votes) {
    }
}
