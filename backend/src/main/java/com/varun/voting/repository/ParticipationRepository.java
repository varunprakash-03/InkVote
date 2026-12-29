package com.varun.voting.repository;

import com.varun.voting.model.Participation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ParticipationRepository extends JpaRepository<Participation, UUID> {

    boolean existsByVoter_IdAndElection_Id(Long voterId, Long electionId);

    long countByElection_Id(Long electionId);
}
