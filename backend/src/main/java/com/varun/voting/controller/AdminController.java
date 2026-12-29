package com.varun.voting.controller;

import com.varun.voting.dto.AuditResponse;
import com.varun.voting.dto.CandidateRequest;
import com.varun.voting.dto.CandidateResponse;
import com.varun.voting.dto.ElectionDetailResponse;
import com.varun.voting.dto.ElectionRequest;
import com.varun.voting.dto.ElectionResponse;
import com.varun.voting.dto.ElectionResultResponse;
import com.varun.voting.dto.PartyRequest;
import com.varun.voting.dto.PartyResponse;
import com.varun.voting.dto.StatsResponse;
import com.varun.voting.service.BallotChain;
import com.varun.voting.service.ElectionService;
import com.varun.voting.service.FaceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private final ElectionService electionService;
    private final BallotChain ballotChain;
    private final FaceService faceService;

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

    @PostMapping("/elections/{id}/candidates")
    @ResponseStatus(HttpStatus.CREATED)
    CandidateResponse addCandidate(@PathVariable Long id, @Valid @RequestBody CandidateRequest request) {
        return electionService.addCandidate(id, request);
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
