package com.varun.voting.model;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OrderBy;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.BatchSize;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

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

    private String biography;

    private UUID photoId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Election election;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Party party;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Constituency constituency;

    @ElementCollection
    @CollectionTable(name = "candidate_term", joinColumns = @JoinColumn(name = "candidate_id"))
    @OrderBy("startYear DESC")
    @BatchSize(size = 100)
    private List<CandidateTerm> terms = new ArrayList<>();

    /** Changed only by CandidateRepository.incrementVoteCount. */
    private long voteCount;

    public Candidate(Election election) {
        this.election = election;
    }

    public void update(String candidateName, Party party, Constituency constituency, UUID photoId,
                       String manifesto, String biography, List<CandidateTerm> terms) {
        this.candidateName = candidateName;
        this.party = party;
        this.constituency = constituency;
        this.photoId = photoId;
        this.manifesto = manifesto;
        this.biography = biography;
        this.terms.clear();
        terms.stream().sorted(Comparator.comparing(CandidateTerm::startYear).reversed()).forEach(this.terms::add);
    }
}
