package com.varun.voting.model;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

/**
 * Records THAT a voter voted, never for whom. The id is random and there is no timestamp, because a
 * sequential id or a time could be lined up with the ballot order to work out who cast which ballot.
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Participation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Voter voter;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Election election;

    public Participation(Voter voter, Election election) {
        this.voter = voter;
        this.election = election;
    }
}
