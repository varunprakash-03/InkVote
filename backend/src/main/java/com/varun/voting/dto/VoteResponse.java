package com.varun.voting.dto;

/** The receipt code is sent once and not stored, so it cannot be shown again. */
public record VoteResponse(String message, String receipt) {
}
