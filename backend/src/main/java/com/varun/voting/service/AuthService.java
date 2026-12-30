package com.varun.voting.service;

import com.varun.voting.dto.LoginRequest;
import com.varun.voting.dto.LoginResponse;
import com.varun.voting.dto.RegisterRequest;
import com.varun.voting.exception.ApiException;
import com.varun.voting.model.Role;
import com.varun.voting.model.Voter;
import com.varun.voting.model.VoterRollEntry;
import com.varun.voting.repository.VoterRepository;
import com.varun.voting.security.JwtService;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private final VoterRepository voterRepository;
    private final VoterRollService voterRollService;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final String dummyHash;

    public AuthService(VoterRepository voterRepository, VoterRollService voterRollService,
                       PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.voterRepository = voterRepository;
        this.voterRollService = voterRollService;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.dummyHash = passwordEncoder.encode("no-such-user");
    }

    /** The account copies the voter list, not the form. The unique voter ID stops a second account. */
    public void register(RegisterRequest request) {
        VoterRollEntry entry = voterRollService.match(request);
        if (voterRepository.existsByVoterIdIgnoreCase(entry.getVoterId())) {
            throw ApiException.conflict("This voter ID is already registered");
        }
        voterRepository.save(new Voter(entry.getFullName(), entry.getVoterId(),
                passwordEncoder.encode(request.password()), Role.VOTER, entry.getConstituency()));
    }

    /** Same message and similar timing for an unknown ID and a wrong password, so IDs cannot be probed. */
    public LoginResponse login(LoginRequest request) {
        // New accounts are stored in capitals. Older ones keep the spelling they were created with.
        Voter voter = voterRepository.findByVoterId(request.voterId())
                .or(() -> voterRepository.findByVoterId(VoterRollService.normalId(request.voterId()))).orElse(null);
        String hash = voter == null ? dummyHash : voter.getPassword();
        if (!passwordEncoder.matches(request.password(), hash) || voter == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid voter ID or password");
        }
        return new LoginResponse(jwtService.generateToken(voter.getVoterId(), voter.getRole()),
                voter.getVoterId(), voter.getFullName(), voter.getRole());
    }
}
