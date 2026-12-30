package com.varun.voting.dto;

public record VoterRollEntryResponse(Long id, String voterId, String fullName, String state, String constituency,
                                     boolean registered) {
}
