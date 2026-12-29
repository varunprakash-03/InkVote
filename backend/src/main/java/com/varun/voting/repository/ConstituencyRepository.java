package com.varun.voting.repository;

import com.varun.voting.model.Constituency;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ConstituencyRepository extends JpaRepository<Constituency, Long> {

    List<Constituency> findAllByOrderByStateAscNameAsc();

    boolean existsByStateIgnoreCaseAndNameIgnoreCase(String state, String name);
}
