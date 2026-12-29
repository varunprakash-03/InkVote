package com.varun.voting.dto;

public record StatsResponse(long totalVoters, long faceRegisteredVoters, long totalElections,
                            long activeElectionBallots) {
}
