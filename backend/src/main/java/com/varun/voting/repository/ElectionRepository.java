package com.varun.voting.repository;

import com.varun.voting.model.Election;
import com.varun.voting.model.ElectionStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface ElectionRepository extends JpaRepository<Election, Long> {

    List<Election> findAllByOrderByIdDesc();

    Optional<Election> findByStatus(ElectionStatus status);

    List<Election> findByStatusOrderByIdDesc(ElectionStatus status);

    boolean existsByStatus(ElectionStatus status);

    /** Freezes the size of the voter list in every constituency that voted. */
    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO election_electorate (election_id, constituency_id, voters)
            SELECT :id, r.constituency_id, count(*) FROM voter_roll_entry r
            WHERE r.constituency_id IN (SELECT c.constituency_id FROM candidate c WHERE c.election_id = :id)
            GROUP BY r.constituency_id
            """)
    void saveElectorate(Long id);

    /** Rows of constituency id and number of voters. */
    @Query(nativeQuery = true, value = "SELECT constituency_id, voters FROM election_electorate WHERE election_id = :id")
    List<Object[]> findElectorate(Long id);

    /** Row lock: votes, start and end for one election run one at a time. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Election e where e.id = :id")
    Optional<Election> findForUpdate(Long id);
}
