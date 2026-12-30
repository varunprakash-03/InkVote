package com.varun.voting.dto;

import com.varun.voting.model.LivenessStep;

import java.time.Instant;
import java.util.List;

/** The voter looks at the camera first, then does each step. One photo is taken for each. */
public record LivenessChallengeResponse(List<LivenessStep> steps, Instant expiresAt) {
}
