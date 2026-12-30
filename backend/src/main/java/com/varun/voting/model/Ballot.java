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
import org.hibernate.annotations.Immutable;

import java.util.UUID;

/** One anonymous vote. Each ballot's hash covers the previous one, forming a chain per election. */
@Entity
@Getter
@Immutable
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Ballot {

    public static final String GENESIS_HASH = "0".repeat(64);

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Election election;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Candidate candidate;

    @Column(name = "chain_position", nullable = false)
    private long position;

    @Column(nullable = false)
    private String previousHash;

    @Column(nullable = false)
    private String hash;

    /** Null for ballots cast before receipts existed. */
    private String receiptHash;

    public Ballot(Election election, Candidate candidate, long position, String previousHash, String receiptHash,
                  String hash) {
        this.election = election;
        this.candidate = candidate;
        this.position = position;
        this.previousHash = previousHash;
        this.receiptHash = receiptHash;
        this.hash = hash;
    }
}
