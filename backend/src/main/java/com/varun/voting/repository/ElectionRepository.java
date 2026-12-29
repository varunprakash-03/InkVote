package com.varun.voting.repository;

import com.varun.voting.model.Election;
import com.varun.voting.model.ElectionStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface ElectionRepository extends JpaRepository<Election, Long> {

    List<Election> findAllByOrderByIdDesc();

    Optional<Election> findByStatus(ElectionStatus status);

    boolean existsByStatus(ElectionStatus status);

    /** Row lock: votes, start and end for one election run one at a time. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Election e where e.id = :id")
    Optional<Election> findForUpdate(Long id);
}
