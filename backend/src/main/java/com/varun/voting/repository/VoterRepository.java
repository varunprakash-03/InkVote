package com.varun.voting.repository;

import com.varun.voting.model.Role;
import com.varun.voting.model.Voter;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Each update is one conditional statement, so parallel requests cannot slip past a check. */
public interface VoterRepository extends JpaRepository<Voter, Long> {

    Optional<Voter> findByVoterId(String voterId);

    boolean existsByVoterId(String voterId);

    boolean existsByVoterIdIgnoreCase(String voterId);

    /** The given IDs must be in capitals. */
    @Query("select upper(v.voterId) from Voter v where upper(v.voterId) in :voterIds")
    List<String> findRegisteredIds(Collection<String> voterIds);

    long countByRole(Role role);

    long countByRoleAndFaceEmbeddingIsNotNull(Role role);

    @Transactional
    @Modifying
    @Query("update Voter v set v.faceEmbedding = :embedding where v.id = :id and v.faceEmbedding is null")
    int registerFace(Long id, String embedding);

    /**
     * Counts an attempt before the face is checked, and locks when the limit is reached. Counting
     * afterwards would let someone send many attempts in parallel before the first failure is saved.
     * Returns 0 when the voter is locked.
     */
    @Transactional
    @Modifying
    @Query(nativeQuery = true, value = """
            UPDATE voter SET
              failed_face_attempts = CASE WHEN face_locked_until IS NULL THEN failed_face_attempts + 1 ELSE 1 END,
              face_locked_until = CASE
                WHEN (CASE WHEN face_locked_until IS NULL THEN failed_face_attempts + 1 ELSE 1 END) >= :maxAttempts
                THEN CAST(:lockUntil AS timestamptz) END
            WHERE id = :id AND (face_locked_until IS NULL OR face_locked_until <= :now)
            """)
    int reserveFaceAttempt(Long id, int maxAttempts, Instant now, Instant lockUntil);

    /** Gives back an attempt that never compared a face, such as an AI service outage. */
    @Transactional
    @Modifying
    @Query("""
            update Voter v set v.failedFaceAttempts = v.failedFaceAttempts - 1, v.faceLockedUntil = null
            where v.id = :id and v.failedFaceAttempts > 0
            """)
    int refundFaceAttempt(Long id);

    @Transactional
    @Modifying
    @Query("""
            update Voter v set v.faceVerifiedUntil = :until, v.failedFaceAttempts = 0, v.faceLockedUntil = null
            where v.id = :id
            """)
    int markFaceVerified(Long id, Instant until);

    @Transactional
    @Modifying
    @Query("update Voter v set v.livenessSteps = :steps, v.livenessExpiresAt = :expiresAt where v.id = :id")
    int openLivenessCheck(Long id, String steps, Instant expiresAt);

    /** Closes the check so it can be answered once. Returns 0 when it is missing, changed or expired. */
    @Transactional
    @Modifying
    @Query("""
            update Voter v set v.livenessSteps = null, v.livenessExpiresAt = null
            where v.id = :id and v.livenessSteps = :steps and v.livenessExpiresAt > :now
            """)
    int consumeLivenessCheck(Long id, String steps, Instant now);

    /** Uses up the verification. Returns 0 when there is none or it has expired. */
    @Transactional
    @Modifying
    @Query("update Voter v set v.faceVerifiedUntil = null where v.id = :id and v.faceVerifiedUntil > :now")
    int consumeFaceVerification(Long id, Instant now);

    @Transactional
    @Modifying
    @Query("""
            update Voter v set v.faceEmbedding = null, v.faceVerifiedUntil = null,
              v.failedFaceAttempts = 0, v.faceLockedUntil = null,
              v.livenessSteps = null, v.livenessExpiresAt = null
            where v.voterId = :voterId
            """)
    int resetFace(String voterId);
}
