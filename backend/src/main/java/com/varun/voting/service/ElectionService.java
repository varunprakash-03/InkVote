package com.varun.voting.service;

import com.varun.voting.dto.CandidateRequest;
import com.varun.voting.dto.CandidateResponse;
import com.varun.voting.dto.ConstituencyRequest;
import com.varun.voting.dto.ConstituencyResponse;
import com.varun.voting.dto.ElectionDetailResponse;
import com.varun.voting.dto.ElectionRequest;
import com.varun.voting.dto.ElectionResponse;
import com.varun.voting.dto.ElectionResultResponse;
import com.varun.voting.dto.ElectionResultResponse.CandidateResult;
import com.varun.voting.dto.ElectionResultResponse.ConstituencyResult;
import com.varun.voting.dto.PartyRequest;
import com.varun.voting.dto.PartyResponse;
import com.varun.voting.dto.StatsResponse;
import com.varun.voting.dto.VoterStatusResponse;
import com.varun.voting.exception.ApiException;
import com.varun.voting.model.Candidate;
import com.varun.voting.model.Constituency;
import com.varun.voting.model.Election;
import com.varun.voting.model.ElectionStatus;
import com.varun.voting.model.Party;
import com.varun.voting.model.Role;
import com.varun.voting.model.Voter;
import com.varun.voting.repository.CandidateRepository;
import com.varun.voting.repository.ConstituencyRepository;
import com.varun.voting.repository.ElectionRepository;
import com.varun.voting.repository.ParticipationRepository;
import com.varun.voting.repository.PartyRepository;
import com.varun.voting.repository.VoterRepository;
import com.varun.voting.repository.VoterRollRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ElectionService {

    private final ElectionRepository electionRepository;
    private final PartyRepository partyRepository;
    private final CandidateRepository candidateRepository;
    private final ParticipationRepository participationRepository;
    private final VoterRepository voterRepository;
    private final ConstituencyRepository constituencyRepository;
    private final VoterRollRepository voterRollRepository;
    private final ImageService imageService;

    // ---- voter ----

    public List<ElectionResponse> activeElections() {
        return electionRepository.findByStatus(ElectionStatus.ACTIVE).map(ElectionResponse::from).stream().toList();
    }

    public List<ConstituencyResponse> constituencies() {
        return constituencyRepository.findAllByOrderByStateAscNameAsc().stream().map(ConstituencyResponse::from).toList();
    }

    public List<ElectionResponse> completedElections() {
        return electionRepository.findByStatusOrderByIdDesc(ElectionStatus.COMPLETED).stream()
                .map(ElectionResponse::from).toList();
    }

    /** Only the candidates this voter can vote for. */
    public List<CandidateResponse> candidatesForVoter(String voterId, Long electionId) {
        if (find(electionId).getStatus() != ElectionStatus.ACTIVE) {
            throw ApiException.conflict("This election is not open for voting");
        }
        Long constituencyId = findVoter(voterId).getConstituency().getId();
        return candidateRepository.findByElection_IdAndConstituency_IdOrderById(electionId, constituencyId).stream()
                .map(CandidateResponse::from).toList();
    }

    public VoterStatusResponse voterStatus(String voterId) {
        Voter voter = findVoter(voterId);
        boolean hasVoted = electionRepository.findByStatus(ElectionStatus.ACTIVE)
                .map(e -> participationRepository.existsByVoter_IdAndElection_Id(voter.getId(), e.getId()))
                .orElse(false);
        return new VoterStatusResponse(voter.isFaceRegistered(), voter.getFaceVerifiedUntil(),
                voter.getFaceLockedUntil(), hasVoted,
                ConstituencyResponse.from(voter.getConstituency()));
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
        return new StatsResponse(voterRollRepository.count(), voterRepository.countByRole(Role.VOTER),
                voterRepository.countByRoleAndFaceEmbeddingIsNotNull(Role.VOTER), electionRepository.count(), ballots);
    }

    @Transactional
    public ElectionResponse create(ElectionRequest request) {
        return ElectionResponse.from(electionRepository.save(new Election(request.title().strip(),
                request.description(), request.startDate(), request.endDate())));
    }

    @Transactional
    public ConstituencyResponse addConstituency(ConstituencyRequest request) {
        String state = request.state().strip();
        String name = request.name().strip();
        if (constituencyRepository.existsByStateIgnoreCaseAndNameIgnoreCase(state, name)) {
            throw ApiException.conflict("This constituency already exists");
        }
        return ConstituencyResponse.from(constituencyRepository.save(new Constituency(state, name)));
    }

    @Transactional
    public PartyResponse addParty(Long electionId, PartyRequest request) {
        return saveParty(new Party(lockUpcoming(electionId)), request);
    }

    @Transactional
    public PartyResponse updateParty(Long electionId, Long partyId, PartyRequest request) {
        lockUpcoming(electionId);
        return saveParty(findParty(electionId, partyId), request);
    }

    private PartyResponse saveParty(Party party, PartyRequest request) {
        String name = request.partyName().strip();
        Long ownId = party.getId() == null ? -1L : party.getId();
        if (partyRepository.existsByElection_IdAndPartyNameIgnoreCaseAndIdNot(
                party.getElection().getId(), name, ownId)) {
            throw ApiException.conflict("This party already exists in the election");
        }
        imageService.requireExists(request.symbolImageId());
        party.update(name, request.symbol(), request.leaderName(), request.symbolImageId());
        return PartyResponse.from(partyRepository.save(party));
    }

    @Transactional
    public CandidateResponse addCandidate(Long electionId, CandidateRequest request) {
        return saveCandidate(new Candidate(lockUpcoming(electionId)), request);
    }

    @Transactional
    public CandidateResponse updateCandidate(Long electionId, Long candidateId, CandidateRequest request) {
        lockUpcoming(electionId);
        return saveCandidate(findCandidate(electionId, candidateId), request);
    }

    @Transactional
    public void removeCandidate(Long electionId, Long candidateId) {
        lockUpcoming(electionId);
        candidateRepository.delete(findCandidate(electionId, candidateId));
    }

    private CandidateResponse saveCandidate(Candidate candidate, CandidateRequest request) {
        Party party = findParty(candidate.getElection().getId(), request.partyId());
        Constituency constituency = constituencyRepository.findById(request.constituencyId())
                .orElseThrow(() -> ApiException.notFound("Constituency not found"));
        imageService.requireExists(request.photoId());
        candidate.update(request.name().strip(), party, constituency, request.photoId(), request.manifesto(),
                request.biography(), request.termModels());
        return CandidateResponse.from(candidateRepository.save(candidate));
    }

    /** One election can be active at a time. A partial unique index enforces the same rule. */
    @Transactional
    public ElectionResponse start(Long electionId) {
        Election election = lockUpcoming(electionId);
        Map<String, Long> candidatesPerPlace = candidateRepository.findByElection_IdOrderById(electionId).stream()
                .collect(Collectors.groupingBy(
                        c -> c.getConstituency().getName() + " (" + c.getConstituency().getState() + ")",
                        TreeMap::new, Collectors.counting()));
        if (candidatesPerPlace.isEmpty()) {
            throw ApiException.conflict("Add at least two candidates before starting");
        }
        candidatesPerPlace.forEach((place, count) -> {
            if (count < 2) {
                throw ApiException.conflict(place + " needs at least two candidates before starting");
            }
        });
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
        electionRepository.saveElectorate(electionId);
        return ElectionResponse.from(election);
    }

    public ElectionResultResponse results(Long electionId) {
        Election election = find(electionId);
        if (election.getStatus() != ElectionStatus.COMPLETED) {
            throw ApiException.conflict("Results are available after the election has ended");
        }
        Map<Long, Long> electorate = electionRepository.findElectorate(electionId).stream()
                .collect(Collectors.toMap(row -> ((Number) row[0]).longValue(), row -> ((Number) row[1]).longValue()));
        List<ConstituencyResult> places = candidateRepository.findByElection_IdOrderById(electionId).stream()
                .collect(Collectors.groupingBy(Candidate::getConstituency)).entrySet().stream()
                .map(e -> constituencyResult(e.getKey(), e.getValue(), electorate.get(e.getKey().getId())))
                .sorted(Comparator.comparing(ConstituencyResult::state).thenComparing(ConstituencyResult::name))
                .toList();
        return new ElectionResultResponse(electionId, election.getTitle(), election.getBallotCount(),
                election.getChainHead(), places);
    }

    private static ConstituencyResult constituencyResult(Constituency place, List<Candidate> candidates, Long votersOnList) {
        return new ConstituencyResult(place.getId(), place.getState(), place.getName(),
                candidates.stream().mapToLong(Candidate::getVoteCount).sum(), votersOnList,
                candidates.stream()
                        .sorted(Comparator.comparingLong(Candidate::getVoteCount).reversed())
                        .map(c -> new CandidateResult(c.getId(), c.getCandidateName(), c.getPhotoId(),
                                c.getParty().getPartyName(), c.getVoteCount()))
                        .toList());
    }

    private List<CandidateResponse> candidates(Long electionId) {
        return candidateRepository.findByElection_IdOrderById(electionId).stream().map(CandidateResponse::from).toList();
    }

    private Voter findVoter(String voterId) {
        return voterRepository.findByVoterId(voterId).orElseThrow(() -> ApiException.notFound("Voter not found"));
    }

    private Party findParty(Long electionId, Long partyId) {
        return partyRepository.findByIdAndElection_Id(partyId, electionId)
                .orElseThrow(() -> ApiException.notFound("Party not found in this election"));
    }

    private Candidate findCandidate(Long electionId, Long candidateId) {
        return candidateRepository.findByIdAndElection_Id(candidateId, electionId)
                .orElseThrow(() -> ApiException.notFound("Candidate not found in this election"));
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
