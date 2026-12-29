package com.varun.voting.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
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

    /** JSON array of floats. The photo it came from is never stored. */
    private String faceEmbedding;

    private Instant faceVerifiedUntil;

    private int failedFaceAttempts;

    private Instant faceLockedUntil;

    public Voter(String fullName, String voterId, String passwordHash, Role role) {
        this.fullName = fullName;
        this.voterId = voterId;
        this.password = passwordHash;
        this.role = role;
    }

    public boolean isFaceRegistered() {
        return faceEmbedding != null;
    }
}
