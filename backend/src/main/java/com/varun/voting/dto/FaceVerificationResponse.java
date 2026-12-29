package com.varun.voting.dto;

import java.time.Instant;

public record FaceVerificationResponse(boolean verified, Instant verifiedUntil, int attemptsRemaining) {
}
