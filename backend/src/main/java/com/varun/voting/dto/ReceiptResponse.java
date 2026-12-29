package com.varun.voting.dto;

/** Never says who the vote was for: a receipt that shows a choice could be used to sell or force a vote. */
public record ReceiptResponse(Status status, String electionTitle) {

    public enum Status { COUNTED, CHANGED, NOT_FOUND }
}
