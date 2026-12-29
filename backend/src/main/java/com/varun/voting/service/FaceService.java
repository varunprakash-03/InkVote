package com.varun.voting.service;

import com.varun.voting.config.AppProperties;
import com.varun.voting.dto.FaceVerificationResponse;
import com.varun.voting.dto.LivenessChallengeResponse;
import com.varun.voting.exception.ApiException;
import com.varun.voting.model.LivenessStep;
import com.varun.voting.model.Voter;
import com.varun.voting.repository.VoterRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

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

    /**
     * Picks the head turns for the next verification. This is what uses up an attempt: if asking were free,
     * someone could keep asking until the steps suit a video they already have.
     */
    public LivenessChallengeResponse challenge(String voterId) {
        Voter voter = findVoter(voterId);
        if (!voter.isFaceRegistered()) {
            throw ApiException.conflict("Register your face first");
        }

        AppProperties.Face config = properties.face();
        Instant now = Instant.now();
        if (voter.getLivenessSteps() != null && voter.getLivenessExpiresAt().isAfter(now)) {
            return new LivenessChallengeResponse(steps(voter), voter.getLivenessExpiresAt());
        }
        if (voterRepository.reserveFaceAttempt(voter.getId(), config.maxFailedAttempts(), now,
                now.plus(config.lockDuration())) == 0) {
            throw new ApiException(HttpStatus.LOCKED, "Too many failed attempts. Try again later.");
        }

        List<LivenessStep> steps = LivenessStep.randomSequence();
        Instant expiresAt = now.plus(config.challengeTtl());
        voterRepository.openLivenessCheck(voter.getId(),
                steps.stream().map(Enum::name).collect(Collectors.joining(",")), expiresAt);
        return new LivenessChallengeResponse(steps, expiresAt);
    }

    /** Frames: one looking at the camera, then one for each step, in order. */
    public FaceVerificationResponse verify(String voterId, List<byte[]> frames) {
        Voter voter = findVoter(voterId);
        if (voter.getLivenessSteps() == null) {
            throw checkClosed();
        }
        List<LivenessStep> steps = steps(voter);
        if (frames.size() != steps.size() + 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Send one photo looking at the camera and one for each step");
        }
        if (voterRepository.consumeLivenessCheck(voter.getId(), voter.getLivenessSteps(), Instant.now()) == 0) {
            throw checkClosed();
        }

        AiFaceClient.LiveResult result;
        try {
            result = aiFaceClient.verifyLive(frames, steps, voter.getFaceEmbedding());
        } catch (RuntimeException e) {
            // Bad photos are a normal result, so an exception means that the face service failed.
            voterRepository.refundFaceAttempt(voter.getId());
            throw e;
        }

        AppProperties.Face config = properties.face();
        if (!result.verified()) {
            int used = findVoter(voterId).getFailedFaceAttempts();
            return new FaceVerificationResponse(false, null, Math.max(0, config.maxFailedAttempts() - used),
                    result.reason());
        }
        Instant until = Instant.now().plus(config.verificationTtl());
        voterRepository.markFaceVerified(voter.getId(), until);
        return new FaceVerificationResponse(true, until, config.maxFailedAttempts(), null);
    }

    public void reset(String voterId) {
        if (voterRepository.resetFace(voterId) == 0) {
            throw ApiException.notFound("Voter not found");
        }
    }

    private Voter findVoter(String voterId) {
        return voterRepository.findByVoterId(voterId).orElseThrow(() -> ApiException.notFound("Voter not found"));
    }

    private static List<LivenessStep> steps(Voter voter) {
        return Arrays.stream(voter.getLivenessSteps().split(",")).map(LivenessStep::valueOf).toList();
    }

    private static ApiException checkClosed() {
        return ApiException.conflict("This check has expired. Start it again.");
    }

    private static ApiException alreadyRegistered() {
        return ApiException.conflict("Your face is already registered. Ask an admin to reset it.");
    }
}
