package com.varun.voting.model;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;

/** Where a voter must look. Left and right are the voter's own. */
public enum LivenessStep {
    LEFT, RIGHT, CENTER;

    private static final int STEPS = 3;
    private static final SecureRandom RANDOM = new SecureRandom();

    /** Three moves, one of 8 orders. It starts away from the centre, and each step differs from the last. */
    public static List<LivenessStep> randomSequence() {
        List<LivenessStep> steps = new ArrayList<>();
        LivenessStep last = CENTER;
        for (int i = 0; i < STEPS; i++) {
            LivenessStep previous = last;
            List<LivenessStep> choices = List.of(values()).stream().filter(step -> step != previous).toList();
            last = choices.get(RANDOM.nextInt(choices.size()));
            steps.add(last);
        }
        return steps;
    }
}
