package com.varun.voting.dto;

import java.time.Instant;

/** hasVoted refers to the election that is active now. */
public record VoterStatusResponse(boolean faceRegistered, Instant faceVerifiedUntil, Instant faceLockedUntil,
                                  boolean hasVoted, ConstituencyResponse constituency) {
}
