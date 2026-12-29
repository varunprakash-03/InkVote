package com.varun.voting.service;

import com.varun.voting.config.AppProperties;
import com.varun.voting.dto.FaceVerificationResponse;
import com.varun.voting.exception.ApiException;
import com.varun.voting.model.Voter;
import com.varun.voting.repository.VoterRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;

/** Not @Transactional: a database connection should not be held open during a slow AI call. */
@Service
@RequiredArgsConstructor
public class FaceService {

    private final VoterRepository voterRepository;
    private final AiFaceClient aiFaceClient;
    private final AppProperties properties;

    /** Can be done once. Otherwise a stolen password would be enough to replace the face and then vote. */
    public void register(String voterId, byte[] image) {
        Voter voter = findVoter(voterId);
        if (voter.isFaceRegistered()) {
            throw alreadyRegistered();
        }
        String embedding = aiFaceClient.createEmbedding(image);
        if (voterRepository.registerFace(voter.getId(), embedding) == 0) {
            throw alreadyRegistered();
        }
    }

    public FaceVerificationResponse verify(String voterId, byte[] image) {
        Voter voter = findVoter(voterId);
        if (!voter.isFaceRegistered()) {
            throw ApiException.conflict("Register your face first");
        }

        AppProperties.Face config = properties.face();
        Instant now = Instant.now();
        if (voterRepository.reserveFaceAttempt(voter.getId(), config.maxFailedAttempts(), now,
                now.plus(config.lockDuration())) == 0) {
            throw new ApiException(HttpStatus.LOCKED, "Too many failed attempts. Try again later.");
        }

        boolean matches;
        try {
            matches = aiFaceClient.matches(image, voter.getFaceEmbedding());
        } catch (RuntimeException e) {
            voterRepository.refundFaceAttempt(voter.getId());
            throw e;
        }

        if (!matches) {
            int used = findVoter(voterId).getFailedFaceAttempts();
            return new FaceVerificationResponse(false, null, Math.max(0, config.maxFailedAttempts() - used));
        }
        Instant until = Instant.now().plus(config.verificationTtl());
        voterRepository.markFaceVerified(voter.getId(), until);
        return new FaceVerificationResponse(true, until, config.maxFailedAttempts());
    }

    public void reset(String voterId) {
        if (voterRepository.resetFace(voterId) == 0) {
            throw ApiException.notFound("Voter not found");
        }
    }

    private Voter findVoter(String voterId) {
        return voterRepository.findByVoterId(voterId).orElseThrow(() -> ApiException.notFound("Voter not found"));
    }

    private static ApiException alreadyRegistered() {
        return ApiException.conflict("Your face is already registered. Ask an admin to reset it.");
    }
}
