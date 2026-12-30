package com.varun.voting.controller;

import com.varun.voting.dto.AuditResponse;
import com.varun.voting.dto.CandidateRequest;
import com.varun.voting.dto.CandidateResponse;
import com.varun.voting.dto.ConstituencyRequest;
import com.varun.voting.dto.ConstituencyResponse;
import com.varun.voting.dto.ElectionDetailResponse;
import com.varun.voting.dto.ElectionRequest;
import com.varun.voting.dto.ElectionResponse;
import com.varun.voting.dto.ElectionResultResponse;
import com.varun.voting.dto.ImageResponse;
import com.varun.voting.dto.MessageResponse;
import com.varun.voting.dto.PartyRequest;
import com.varun.voting.dto.PartyResponse;
import com.varun.voting.dto.StatsResponse;
import com.varun.voting.dto.VoterRollEntryRequest;
import com.varun.voting.dto.VoterRollEntryResponse;
import com.varun.voting.dto.VoterRollImportResponse;
import com.varun.voting.service.BallotChain;
import com.varun.voting.service.ElectionService;
import com.varun.voting.service.FaceService;
import com.varun.voting.service.ImageService;
import com.varun.voting.service.VoterRollService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private final ElectionService electionService;
    private final BallotChain ballotChain;
    private final FaceService faceService;
    private final ImageService imageService;
    private final VoterRollService voterRollService;

    @GetMapping("/stats")
    StatsResponse stats() {
        return electionService.stats();
    }

    @GetMapping("/elections")
    List<ElectionResponse> elections() {
        return electionService.allElections();
    }

    @PostMapping("/elections")
    @ResponseStatus(HttpStatus.CREATED)
    ElectionResponse createElection(@Valid @RequestBody ElectionRequest request) {
        return electionService.create(request);
    }

    @GetMapping("/elections/{id}")
    ElectionDetailResponse election(@PathVariable Long id) {
        return electionService.detail(id);
    }

    @PostMapping("/elections/{id}/parties")
    @ResponseStatus(HttpStatus.CREATED)
    PartyResponse addParty(@PathVariable Long id, @Valid @RequestBody PartyRequest request) {
        return electionService.addParty(id, request);
    }

    @PutMapping("/elections/{id}/parties/{partyId}")
    PartyResponse updateParty(@PathVariable Long id, @PathVariable Long partyId,
                              @Valid @RequestBody PartyRequest request) {
        return electionService.updateParty(id, partyId, request);
    }

    @PostMapping("/elections/{id}/candidates")
    @ResponseStatus(HttpStatus.CREATED)
    CandidateResponse addCandidate(@PathVariable Long id, @Valid @RequestBody CandidateRequest request) {
        return electionService.addCandidate(id, request);
    }

    @PutMapping("/elections/{id}/candidates/{candidateId}")
    CandidateResponse updateCandidate(@PathVariable Long id, @PathVariable Long candidateId,
                                      @Valid @RequestBody CandidateRequest request) {
        return electionService.updateCandidate(id, candidateId, request);
    }

    @DeleteMapping("/elections/{id}/candidates/{candidateId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeCandidate(@PathVariable Long id, @PathVariable Long candidateId) {
        electionService.removeCandidate(id, candidateId);
    }

    @PostMapping("/constituencies")
    @ResponseStatus(HttpStatus.CREATED)
    ConstituencyResponse addConstituency(@Valid @RequestBody ConstituencyRequest request) {
        return electionService.addConstituency(request);
    }

    @GetMapping("/voter-roll")
    List<VoterRollEntryResponse> voterRoll(@RequestParam(defaultValue = "") String search) {
        return voterRollService.search(search);
    }

    @PostMapping("/voter-roll")
    @ResponseStatus(HttpStatus.CREATED)
    MessageResponse addToVoterRoll(@Valid @RequestBody VoterRollEntryRequest request) {
        voterRollService.add(request);
        return new MessageResponse("Added to the voter list");
    }

    /** A CSV file with the columns voter_id, full_name, state and constituency. */
    @PostMapping("/voter-roll/import")
    VoterRollImportResponse importVoterRoll(@RequestParam MultipartFile file) throws IOException {
        return voterRollService.importCsv(file.getBytes());
    }

    @DeleteMapping("/voter-roll/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeFromVoterRoll(@PathVariable Long id) {
        voterRollService.remove(id);
    }

    /** Upload a candidate photo or party symbol first, then send its id with the candidate or party. */
    @PostMapping("/images")
    @ResponseStatus(HttpStatus.CREATED)
    ImageResponse uploadImage(@RequestParam MultipartFile image) throws IOException {
        return new ImageResponse(imageService.store(image.getBytes()));
    }

    @PostMapping("/elections/{id}/start")
    ElectionResponse start(@PathVariable Long id) {
        return electionService.start(id);
    }

    @PostMapping("/elections/{id}/end")
    ElectionResponse end(@PathVariable Long id) {
        return electionService.end(id);
    }

    @GetMapping("/elections/{id}/results")
    ElectionResultResponse results(@PathVariable Long id) {
        return electionService.results(id);
    }

    @GetMapping("/elections/{id}/audit")
    AuditResponse audit(@PathVariable Long id) {
        return ballotChain.verify(id);
    }

    /** For a voter whose appearance changed or whose enrolment went wrong. */
    @DeleteMapping("/voters/{voterId}/face")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void resetFace(@PathVariable String voterId) {
        faceService.reset(voterId);
    }
}
