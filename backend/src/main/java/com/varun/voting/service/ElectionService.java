package com.varun.voting.service;

import com.varun.voting.dto.CandidateRequest;
import com.varun.voting.dto.CandidateResponse;
import com.varun.voting.dto.ElectionDetailResponse;
import com.varun.voting.dto.ElectionRequest;
import com.varun.voting.dto.ElectionResponse;
import com.varun.voting.dto.ElectionResultResponse;
import com.varun.voting.dto.PartyRequest;
import com.varun.voting.dto.PartyResponse;
import com.varun.voting.dto.StatsResponse;
import com.varun.voting.dto.VoterStatusResponse;
import com.varun.voting.exception.ApiException;
import com.varun.voting.model.Candidate;
import com.varun.voting.model.Election;
import com.varun.voting.model.ElectionStatus;
import com.varun.voting.model.Party;
import com.varun.voting.model.Role;
import com.varun.voting.model.Voter;
import com.varun.voting.repository.CandidateRepository;
import com.varun.voting.repository.ElectionRepository;
import com.varun.voting.repository.ParticipationRepository;
import com.varun.voting.repository.PartyRepository;
import com.varun.voting.repository.VoterRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ElectionService {

    private final ElectionRepository electionRepository;
    private final PartyRepository partyRepository;
    private final CandidateRepository candidateRepository;
    private final ParticipationRepository participationRepository;
    private final VoterRepository voterRepository;

    // ---- voter ----

    public List<ElectionResponse> activeElections() {
        return electionRepository.findByStatus(ElectionStatus.ACTIVE).map(ElectionResponse::from).stream().toList();
    }

    public List<CandidateResponse> candidatesOfActiveElection(Long electionId) {
        if (find(electionId).getStatus() != ElectionStatus.ACTIVE) {
            throw ApiException.conflict("This election is not open for voting");
        }
        return candidates(electionId);
    }

    public VoterStatusResponse voterStatus(String voterId) {
        Voter voter = voterRepository.findByVoterId(voterId)
                .orElseThrow(() -> ApiException.notFound("Voter not found"));
        boolean hasVoted = electionRepository.findByStatus(ElectionStatus.ACTIVE)
                .map(e -> participationRepository.existsByVoter_IdAndElection_Id(voter.getId(), e.getId()))
                .orElse(false);
        return new VoterStatusResponse(voter.isFaceRegistered(), voter.getFaceVerifiedUntil(),
                voter.getFaceLockedUntil(), hasVoted);
    }

    // ---- admin ----

    public List<ElectionResponse> allElections() {
        return electionRepository.findAllByOrderByIdDesc().stream().map(ElectionResponse::from).toList();
    }

    public ElectionDetailResponse detail(Long electionId) {
        return new ElectionDetailResponse(ElectionResponse.from(find(electionId)),
                partyRepository.findByElection_IdOrderById(electionId).stream().map(PartyResponse::from).toList(),
                candidates(electionId));
    }

    public StatsResponse stats() {
        long ballots = electionRepository.findByStatus(ElectionStatus.ACTIVE).map(Election::getBallotCount).orElse(0L);
        return new StatsResponse(voterRepository.countByRole(Role.VOTER),
                voterRepository.countByRoleAndFaceEmbeddingIsNotNull(Role.VOTER), electionRepository.count(), ballots);
    }

    @Transactional
    public ElectionResponse create(ElectionRequest request) {
        return ElectionResponse.from(electionRepository.save(new Election(request.title().strip(),
                request.description(), request.startDate(), request.endDate())));
    }

    @Transactional
    public PartyResponse addParty(Long electionId, PartyRequest request) {
        Election election = lockUpcoming(electionId);
        String name = request.partyName().strip();
        if (partyRepository.existsByElection_IdAndPartyNameIgnoreCase(electionId, name)) {
            throw ApiException.conflict("This party already exists in the election");
        }
        return PartyResponse.from(partyRepository.save(new Party(name, request.symbol(), election)));
    }

    @Transactional
    public CandidateResponse addCandidate(Long electionId, CandidateRequest request) {
        lockUpcoming(electionId);
        Party party = partyRepository.findByIdAndElection_Id(request.partyId(), electionId)
                .orElseThrow(() -> ApiException.notFound("Party not found in this election"));
        return CandidateResponse.from(candidateRepository.save(
                new Candidate(request.name().strip(), request.manifesto(), party)));
    }

    /** One election can be active at a time. A partial unique index enforces the same rule. */
    @Transactional
    public ElectionResponse start(Long electionId) {
        Election election = lockUpcoming(electionId);
        if (candidateRepository.countByElection_Id(electionId) < 2) {
            throw ApiException.conflict("Add at least two candidates before starting");
        }
        if (electionRepository.existsByStatus(ElectionStatus.ACTIVE)) {
            throw ApiException.conflict("Another election is active. End it first.");
        }
        election.setStatus(ElectionStatus.ACTIVE);
        return ElectionResponse.from(election);
    }

    @Transactional
    public ElectionResponse end(Long electionId) {
        Election election = lock(electionId);
        if (election.getStatus() != ElectionStatus.ACTIVE) {
            throw ApiException.conflict("Only an active election can be ended");
        }
        election.setStatus(ElectionStatus.COMPLETED);
        return ElectionResponse.from(election);
    }

    public ElectionResultResponse results(Long electionId) {
        Election election = find(electionId);
        if (election.getStatus() != ElectionStatus.COMPLETED) {
            throw ApiException.conflict("Results are available after the election has ended");
        }
        List<ElectionResultResponse.CandidateResult> rows = candidateRepository
                .findByElection_IdOrderById(electionId).stream()
                .sorted(Comparator.comparingLong(Candidate::getVoteCount).reversed())
                .map(c -> new ElectionResultResponse.CandidateResult(c.getId(), c.getCandidateName(),
                        c.getParty().getPartyName(), c.getVoteCount()))
                .toList();
        return new ElectionResultResponse(electionId, election.getTitle(), election.getBallotCount(),
                election.getChainHead(), rows);
    }

    private List<CandidateResponse> candidates(Long electionId) {
        return candidateRepository.findByElection_IdOrderById(electionId).stream().map(CandidateResponse::from).toList();
    }

    private Election find(Long id) {
        return electionRepository.findById(id).orElseThrow(() -> ApiException.notFound("Election not found"));
    }

    private Election lock(Long id) {
        return electionRepository.findForUpdate(id).orElseThrow(() -> ApiException.notFound("Election not found"));
    }

    private Election lockUpcoming(Long id) {
        Election election = lock(id);
        if (election.getStatus() != ElectionStatus.UPCOMING) {
            throw ApiException.conflict("This election has already started");
        }
        return election;
    }
}
