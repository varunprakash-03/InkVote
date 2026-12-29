package com.varun.voting.service;

import com.varun.voting.dto.LoginRequest;
import com.varun.voting.dto.LoginResponse;
import com.varun.voting.dto.RegisterRequest;
import com.varun.voting.exception.ApiException;
import com.varun.voting.model.Constituency;
import com.varun.voting.model.Role;
import com.varun.voting.model.Voter;
import com.varun.voting.repository.ConstituencyRepository;
import com.varun.voting.repository.VoterRepository;
import com.varun.voting.security.JwtService;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private final VoterRepository voterRepository;
    private final ConstituencyRepository constituencyRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final String dummyHash;

    public AuthService(VoterRepository voterRepository, ConstituencyRepository constituencyRepository,
                       PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.voterRepository = voterRepository;
        this.constituencyRepository = constituencyRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.dummyHash = passwordEncoder.encode("no-such-user");
    }

    public void register(RegisterRequest request) {
        if (voterRepository.existsByVoterId(request.voterId())) {
            throw ApiException.conflict("This voter ID is already registered");
        }
        Constituency constituency = constituencyRepository.findById(request.constituencyId())
                .orElseThrow(() -> ApiException.notFound("Constituency not found"));
        voterRepository.save(new Voter(request.fullName().strip(), request.voterId(),
                passwordEncoder.encode(request.password()), Role.VOTER, constituency));
    }

    /** Same message and similar timing for an unknown ID and a wrong password, so IDs cannot be probed. */
    public LoginResponse login(LoginRequest request) {
        Voter voter = voterRepository.findByVoterId(request.voterId()).orElse(null);
        String hash = voter == null ? dummyHash : voter.getPassword();
        if (!passwordEncoder.matches(request.password(), hash) || voter == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid voter ID or password");
        }
        return new LoginResponse(jwtService.generateToken(voter.getVoterId(), voter.getRole()),
                voter.getVoterId(), voter.getFullName(), voter.getRole());
    }
}
