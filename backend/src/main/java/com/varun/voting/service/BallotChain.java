package com.varun.voting.service;

import com.varun.voting.config.AppProperties;
import com.varun.voting.dto.AuditResponse;
import com.varun.voting.exception.ApiException;
import com.varun.voting.model.Ballot;
import com.varun.voting.model.Candidate;
import com.varun.voting.model.Election;
import com.varun.voting.repository.BallotRepository;
import com.varun.voting.repository.CandidateRepository;
import com.varun.voting.repository.ElectionRepository;
import com.varun.voting.repository.ParticipationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

/**
 * Tamper-evident ballot log. Each hash is an HMAC over the ballot and the previous hash, so editing,
 * removing or reordering a ballot breaks every later link. The key lives outside the database: with a
 * plain SHA-256 chain, anyone with write access to the table could simply recompute it.
 */
@Service
public class BallotChain {

    private final BallotRepository ballotRepository;
    private final ElectionRepository electionRepository;
    private final CandidateRepository candidateRepository;
    private final ParticipationRepository participationRepository;
    private final SecretKeySpec key;

    public BallotChain(BallotRepository ballotRepository, ElectionRepository electionRepository,
                       CandidateRepository candidateRepository, ParticipationRepository participationRepository,
                       AppProperties properties) {
        this.ballotRepository = ballotRepository;
        this.electionRepository = electionRepository;
        this.candidateRepository = candidateRepository;
        this.participationRepository = participationRepository;
        this.key = new SecretKeySpec(properties.ballot().hmacKey().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    /** The caller must hold the election row lock, otherwise two ballots could take the same position. */
    void append(Election election, Candidate candidate, String receiptHash) {
        long position = election.getBallotCount() + 1;
        String previous = election.getChainHead();
        String hash = hash(election.getId(), candidate.getId(), position, previous, receiptHash);
        ballotRepository.save(new Ballot(election, candidate, position, previous, receiptHash, hash));
        election.advanceChain(hash);
    }

    /** Recomputes the whole chain from one consistent snapshot and compares it with the stored totals. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public AuditResponse verify(Long electionId) {
        Election election = electionRepository.findById(electionId)
                .orElseThrow(() -> ApiException.notFound("Election not found"));
        List<Ballot> ballots = ballotRepository.findByElection_IdOrderByPosition(electionId);
        List<String> problems = new ArrayList<>();
        Map<Long, Long> counted = new HashMap<>();

        String previous = Ballot.GENESIS_HASH;
        long expected = 1;
        for (Ballot ballot : ballots) {
            boolean intact = ballot.getPosition() == expected
                    && ballot.getPreviousHash().equals(previous)
                    && isIntact(ballot);
            if (!intact) {
                problems.add("Chain is broken at position " + expected);
                break;
            }
            previous = ballot.getHash();
            expected++;
        }
        ballots.forEach(b -> counted.merge(b.getCandidate().getId(), 1L, Long::sum));

        if (ballots.size() != election.getBallotCount() || problems.isEmpty() && !previous.equals(election.getChainHead())) {
            problems.add("Ballots do not match the recorded end of the chain");
        }
        if (ballots.size() != participationRepository.countByElection_Id(electionId)) {
            problems.add("Number of ballots differs from the number of voters who took part");
        }
        if (candidateRepository.findByElection_IdOrderById(electionId).stream()
                .anyMatch(c -> c.getVoteCount() != counted.getOrDefault(c.getId(), 0L))) {
            problems.add("Candidate totals differ from the ballots");
        }
        return new AuditResponse(problems.isEmpty(), ballots.size(), election.getChainHead(), problems);
    }

    /** True when nothing in this ballot has changed since it was cast. */
    boolean isIntact(Ballot ballot) {
        return ballot.getHash().equals(hash(ballot.getElection().getId(), ballot.getCandidate().getId(),
                ballot.getPosition(), ballot.getPreviousHash(), ballot.getReceiptHash()));
    }

    /** Ballots from before receipts existed keep the v1 format, so their hashes still match. */
    private String hash(Long electionId, Long candidateId, long position, String previousHash, String receiptHash) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            String payload = (receiptHash == null ? "v1|" : "v2|" + receiptHash + '|')
                    + electionId + '|' + position + '|' + candidateId + '|' + previousHash;
            return HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 is not available", e);
        }
    }
}
