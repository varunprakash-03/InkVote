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

import java.util.UUID;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Party {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String partyName;

    /** What the symbol shows, such as "Lamp". */
    private String symbol;

    private String leaderName;

    private UUID symbolImageId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Election election;

    public Party(Election election) {
        this.election = election;
    }

    public void update(String partyName, String symbol, String leaderName, UUID symbolImageId) {
        this.partyName = partyName;
        this.symbol = symbol;
        this.leaderName = leaderName;
        this.symbolImageId = symbolImageId;
    }
}
