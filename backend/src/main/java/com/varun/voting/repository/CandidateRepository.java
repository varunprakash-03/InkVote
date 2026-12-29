package com.varun.voting.repository;

import com.varun.voting.model.Candidate;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface CandidateRepository extends JpaRepository<Candidate, Long> {

    @EntityGraph(attributePaths = "party")
    List<Candidate> findByElection_IdOrderById(Long electionId);

    Optional<Candidate> findByIdAndElection_Id(Long id, Long electionId);

    long countByElection_Id(Long electionId);

    @Modifying
    @Query("update Candidate c set c.voteCount = c.voteCount + 1 where c.id = :id")
    int incrementVoteCount(Long id);
}
