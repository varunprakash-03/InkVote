package com.varun.voting.repository;

import com.varun.voting.model.Party;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PartyRepository extends JpaRepository<Party, Long> {

    List<Party> findByElection_IdOrderById(Long electionId);

    Optional<Party> findByIdAndElection_Id(Long id, Long electionId);

    boolean existsByElection_IdAndPartyNameIgnoreCaseAndIdNot(Long electionId, String partyName, Long id);
}
