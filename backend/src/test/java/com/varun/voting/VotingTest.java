package com.varun.voting;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class VotingTest extends IntegrationTest {

    @Test
    void tenParallelVotesFromOneVoterCountOnce() throws Exception {
        createVerifiedVoter("VOTER1");
        List<Callable<Integer>> requests = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            requests.add(() -> voteStatus("VOTER1"));
        }

        List<Integer> statuses = runTogether(requests);

        assertThat(statuses).filteredOn(s -> s == 201).hasSize(1);
        assertThat(statuses).filteredOn(s -> s == 409).hasSize(9);
        assertThat(count("ballot")).isEqualTo(1);
        assertThat(count("participation")).isEqualTo(1);
        assertThat(votesFor(candidateA)).isEqualTo(1);
    }

    @Test
    void parallelVotesFromDifferentVotersAreAllCounted() throws Exception {
        List<Callable<Integer>> requests = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            String voterId = "VOTER" + i;
            createVerifiedVoter(voterId);
            requests.add(() -> voteStatus(voterId));
        }

        assertThat(runTogether(requests)).containsOnly(201);
        assertThat(votesFor(candidateA)).isEqualTo(20);
        audit().andExpect(jsonPath("$.valid").value(true)).andExpect(jsonPath("$.ballotsChecked").value(20));
    }

    @Test
    void databaseItselfRejectsASecondParticipation() throws Exception {
        createVerifiedVoter("VOTER1");
        mvc.perform(vote("VOTER1", electionId, candidateA)).andExpect(status().isCreated());
        assertThatThrownBy(() -> jdbc.update("INSERT INTO participation (id, voter_id, election_id) "
                + "SELECT gen_random_uuid(), voter_id, election_id FROM participation"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void sameVoterCanVoteInTheNextElection() throws Exception {
        createVerifiedVoter("VOTER1");
        mvc.perform(vote("VOTER1", electionId, candidateA)).andExpect(status().isCreated());
        jdbc.update("UPDATE election SET status = 'COMPLETED'");
        long next = createElection("ACTIVE");
        long candidate = createCandidate(next, "Chitra");
        setVerifiedUntil("VOTER1", "now() + interval '2 minutes'");
        mvc.perform(vote("VOTER1", next, candidate)).andExpect(status().isCreated());
    }

    @Test
    void faceVerificationIsRequiredExpiresAndIsUsedUp() throws Exception {
        createVoter("VOTER1");
        mvc.perform(vote("VOTER1", electionId, candidateA)).andExpect(status().isForbidden());
        setVerifiedUntil("VOTER1", "now() - interval '1 second'");
        mvc.perform(vote("VOTER1", electionId, candidateA)).andExpect(status().isForbidden());
        setVerifiedUntil("VOTER1", "now() + interval '2 minutes'");
        mvc.perform(vote("VOTER1", electionId, candidateA)).andExpect(status().isCreated());
        assertThat(count("voter WHERE voter_id = 'VOTER1' AND face_verified_until IS NULL")).isEqualTo(1);
    }

    @Test
    void rejectsClosedElectionsAndForeignCandidatesWithoutUsingTheVerification() throws Exception {
        createVerifiedVoter("VOTER1");
        long closed = createElection("COMPLETED");
        long upcoming = createElection("UPCOMING");
        long outsider = createCandidate(closed, "Outsider");
        mvc.perform(vote("VOTER1", closed, outsider)).andExpect(status().isConflict());
        mvc.perform(vote("VOTER1", upcoming, outsider)).andExpect(status().isConflict());
        mvc.perform(vote("VOTER1", electionId, outsider)).andExpect(status().isNotFound());
        mvc.perform(vote("VOTER1", 9999, candidateA)).andExpect(status().isNotFound());
        mvc.perform(vote("VOTER1", electionId, candidateA)).andExpect(status().isCreated());
    }

    @Test
    void ballotAndParticipationCannotBeJoined() {
        assertThat(columns("ballot")).noneMatch(c -> c.contains("voter") || c.contains("time") || c.contains("_at"));
        assertThat(columns("participation")).containsExactlyInAnyOrder("id", "voter_id", "election_id");
    }

    @Test
    void auditDetectsAChangedBallot() throws Exception {
        castThreeVotes();
        audit().andExpect(jsonPath("$.valid").value(true));
        jdbc.update("UPDATE ballot SET candidate_id = ? WHERE chain_position = 2", candidateB);
        audit().andExpect(jsonPath("$.valid").value(false));
    }

    @Test
    void auditDetectsADeletedLastBallot() throws Exception {
        castThreeVotes();
        jdbc.update("DELETE FROM ballot WHERE chain_position = 3");
        audit().andExpect(jsonPath("$.valid").value(false));
    }

    @Test
    void auditDetectsAChangedTotal() throws Exception {
        castThreeVotes();
        jdbc.update("UPDATE candidate SET vote_count = vote_count + 5 WHERE id = ?", candidateB);
        audit().andExpect(jsonPath("$.valid").value(false));
    }

    private void castThreeVotes() throws Exception {
        for (int i = 1; i <= 3; i++) {
            createVerifiedVoter("VOTER" + i);
            mvc.perform(vote("VOTER" + i, electionId, candidateA)).andExpect(status().isCreated());
        }
    }

    private org.springframework.test.web.servlet.ResultActions audit() throws Exception {
        return mvc.perform(asAdmin(get("/api/admin/elections/{id}/audit", electionId))).andExpect(status().isOk());
    }

    private int voteStatus(String voterId) throws Exception {
        return mvc.perform(vote(voterId, electionId, candidateA)).andReturn().getResponse().getStatus();
    }

    private long votesFor(long candidateId) {
        return jdbc.queryForObject("SELECT vote_count FROM candidate WHERE id = ?", Long.class, candidateId);
    }

    private List<String> columns(String table) {
        return jdbc.queryForList("SELECT column_name FROM information_schema.columns WHERE table_name = ?",
                String.class, table);
    }

    /** Releases all requests at the same moment. */
    private static List<Integer> runTogether(List<Callable<Integer>> tasks) throws Exception {
        CyclicBarrier barrier = new CyclicBarrier(tasks.size());
        try (ExecutorService pool = Executors.newFixedThreadPool(tasks.size())) {
            List<Future<Integer>> futures = tasks.stream().map(task -> pool.submit(() -> {
                barrier.await();
                return task.call();
            })).toList();
            List<Integer> results = new ArrayList<>();
            for (Future<Integer> future : futures) {
                results.add(future.get());
            }
            return results;
        }
    }
}
