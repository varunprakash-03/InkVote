package com.varun.voting.repository;

import com.varun.voting.dto.VoterRollEntryResponse;
import com.varun.voting.model.VoterRollEntry;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface VoterRollRepository extends JpaRepository<VoterRollEntry, Long> {

    Optional<VoterRollEntry> findByVoterId(String voterId);

    boolean existsByVoterId(String voterId);

    List<VoterRollEntry> findByVoterIdIn(Collection<String> voterIds);

    /** An empty search text matches everyone. */
    @Query("""
            select new com.varun.voting.dto.VoterRollEntryResponse(r.id, r.voterId, r.fullName, c.state, c.name,
              case when exists (select 1 from Voter v where upper(v.voterId) = r.voterId) then true else false end)
            from VoterRollEntry r join r.constituency c
            where locate(upper(:text), r.voterId) > 0 or locate(upper(:text), upper(r.fullName)) > 0
            order by r.voterId
            """)
    List<VoterRollEntryResponse> search(String text, Limit limit);
}
