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

/** One person on the official voter list. Only they can register with this voter ID. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class VoterRollEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Always in capitals. */
    @Column(nullable = false)
    private String voterId;

    @Column(nullable = false)
    private String fullName;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Constituency constituency;

    public VoterRollEntry(String voterId, String fullName, Constituency constituency) {
        this.voterId = voterId;
        update(fullName, constituency);
    }

    public void update(String fullName, Constituency constituency) {
        this.fullName = fullName;
        this.constituency = constituency;
    }
}
