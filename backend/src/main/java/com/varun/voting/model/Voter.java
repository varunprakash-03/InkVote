package com.varun.voting.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToOne;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** Face fields are changed only by the atomic queries in VoterRepository, so there are no setters. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Voter {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String fullName;

    @Column(nullable = false)
    private String voterId;

    @Column(nullable = false)
    private String password;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    /** Null only for admins. Taken from the voter list at registration. */
    @ManyToOne(fetch = FetchType.LAZY)
    private Constituency constituency;

    /** JSON array of floats. The photo it came from is never stored. */
    private String faceEmbedding;

    private Instant faceVerifiedUntil;

    private int failedFaceAttempts;

    private Instant faceLockedUntil;

    /** Comma-separated LivenessStep names. Null when no check is open. */
    private String livenessSteps;

    private Instant livenessExpiresAt;

    public Voter(String fullName, String voterId, String passwordHash, Role role, Constituency constituency) {
        this.fullName = fullName;
        this.voterId = voterId;
        this.password = passwordHash;
        this.role = role;
        this.constituency = constituency;
    }

    public boolean isFaceRegistered() {
        return faceEmbedding != null;
    }
}
