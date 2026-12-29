package com.varun.voting.service;

import com.varun.voting.exception.ApiException;
import com.varun.voting.model.Candidate;
import com.varun.voting.model.Election;
import com.varun.voting.model.ElectionStatus;
import com.varun.voting.model.Participation;
import com.varun.voting.model.Voter;
import com.varun.voting.repository.CandidateRepository;
import com.varun.voting.repository.ElectionRepository;
import com.varun.voting.repository.ParticipationRepository;
import com.varun.voting.repository.VoterRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
@RequiredArgsConstructor
public class VoteService {

    private final VoterRepository voterRepository;
    private final ElectionRepository electionRepository;
    private final CandidateRepository candidateRepository;
    private final ParticipationRepository participationRepository;
    private final BallotChain ballotChain;

    /**
     * All or nothing: if any step fails, no participation, ballot or count is saved and the face
     * verification is not used up. The unique (voter, election) constraint is the final guard.
     *
     * @return the receipt code, which is not stored anywhere
     */
    @Transactional
    public String castVote(String voterId, Long electionId, Long candidateId) {
        // The lock also stops an admin from ending the election halfway through a vote.
        Election election = electionRepository.findForUpdate(electionId)
                .orElseThrow(() -> ApiException.notFound("Election not found"));
        if (election.getStatus() != ElectionStatus.ACTIVE) {
            throw ApiException.conflict("This election is not open for voting");
        }
        Voter voter = voterRepository.findByVoterId(voterId)
                .orElseThrow(() -> ApiException.notFound("Voter not found"));
        if (participationRepository.existsByVoter_IdAndElection_Id(voter.getId(), electionId)) {
            throw ApiException.conflict("You have already voted in this election");
        }
        Candidate candidate = candidateRepository.findByIdAndElection_Id(candidateId, electionId)
                .orElseThrow(() -> ApiException.notFound("Candidate not found in this election"));
        if (!candidate.getConstituency().getId().equals(voter.getConstituency().getId())) {
            throw ApiException.forbidden("This candidate is not standing in your constituency");
        }
        if (voterRepository.consumeFaceVerification(voter.getId(), Instant.now()) == 0) {
            throw ApiException.forbidden("Face verification is missing or has expired. Verify your face again.");
        }

        participationRepository.saveAndFlush(new Participation(voter, election));
        String receipt = ReceiptService.newCode();
        ballotChain.append(election, candidate, ReceiptService.hash(receipt));
        candidateRepository.incrementVoteCount(candidateId);
        return receipt;
    }
}
