package com.varun.voting.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Candidate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String candidateName;

    private String manifesto;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Election election;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Party party;

    /** Changed only by CandidateRepository.incrementVoteCount. */
    private long voteCount;

    public Candidate(String candidateName, String manifesto, Party party) {
        this.candidateName = candidateName;
        this.manifesto = manifesto;
        this.party = party;
        this.election = party.getElection();
    }
}
