package com.varun.voting.repository;

import com.varun.voting.model.Candidate;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface CandidateRepository extends JpaRepository<Candidate, Long> {

    @EntityGraph(attributePaths = {"party", "constituency"})
    List<Candidate> findByElection_IdOrderById(Long electionId);

    @EntityGraph(attributePaths = {"party", "constituency"})
    List<Candidate> findByElection_IdAndConstituency_IdOrderById(Long electionId, Long constituencyId);

    Optional<Candidate> findByIdAndElection_Id(Long id, Long electionId);

    @Modifying
    @Query("update Candidate c set c.voteCount = c.voteCount + 1 where c.id = :id")
    int incrementVoteCount(Long id);
}
