package com.varun.voting.dto;

import java.time.Instant;

/** The reason is set only on failure: NO_FACE, SEVERAL_FACES, WRONG_TURN or NOT_MATCHED. */
public record FaceVerificationResponse(boolean verified, Instant verifiedUntil, int attemptsRemaining, String reason) {
}
