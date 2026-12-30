package com.varun.voting.controller;

import com.varun.voting.dto.CandidateResponse;
import com.varun.voting.dto.ElectionResponse;
import com.varun.voting.dto.ElectionResultResponse;
import com.varun.voting.dto.VoteRequest;
import com.varun.voting.dto.VoteResponse;
import com.varun.voting.dto.VoterStatusResponse;
import com.varun.voting.service.ElectionService;
import com.varun.voting.service.VoteService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.List;

/** The voter is always the token's subject. No endpoint accepts a voter ID from the client. */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class VoterController {

    private final ElectionService electionService;
    private final VoteService voteService;

    @GetMapping("/voter/status")
    VoterStatusResponse status(Principal principal) {
        return electionService.voterStatus(principal.getName());
    }

    @GetMapping("/elections/active")
    List<ElectionResponse> activeElections() {
        return electionService.activeElections();
    }

    @GetMapping("/elections/completed")
    List<ElectionResponse> completedElections() {
        return electionService.completedElections();
    }

    @GetMapping("/elections/{electionId}/results")
    ElectionResultResponse results(@PathVariable Long electionId) {
        return electionService.results(electionId);
    }

    @GetMapping("/elections/{electionId}/candidates")
    List<CandidateResponse> candidates(@PathVariable Long electionId, Principal principal) {
        return electionService.candidatesForVoter(principal.getName(), electionId);
    }

    @PostMapping("/elections/{electionId}/votes")
    @ResponseStatus(HttpStatus.CREATED)
    VoteResponse castVote(@PathVariable Long electionId, @Valid @RequestBody VoteRequest request,
                             Principal principal) {
        String receipt = voteService.castVote(principal.getName(), electionId, request.candidateId());
        return new VoteResponse("Your vote has been recorded", receipt);
    }
}
