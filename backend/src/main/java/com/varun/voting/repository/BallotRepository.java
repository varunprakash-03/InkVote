package com.varun.voting.repository;

import com.varun.voting.model.Ballot;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BallotRepository extends JpaRepository<Ballot, UUID> {

    List<Ballot> findByElection_IdOrderByPosition(Long electionId);

    Optional<Ballot> findByReceiptHash(String receiptHash);
}
