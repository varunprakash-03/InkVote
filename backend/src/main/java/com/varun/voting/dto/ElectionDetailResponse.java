package com.varun.voting.dto;

import java.util.List;

public record ElectionDetailResponse(ElectionResponse election, List<PartyResponse> parties,
                                     List<CandidateResponse> candidates) {
}
