package com.varun.voting.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/** An office the candidate held before. endYear is null while they still hold it. */
@Embeddable
public record CandidateTerm(
        @Column(nullable = false) String office,
        @Column(nullable = false) Integer startYear,
        Integer endYear,
        String workDone) {
}
