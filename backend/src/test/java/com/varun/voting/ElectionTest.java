package com.varun.voting;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ElectionTest extends IntegrationTest {

    @Test
    void creatingAnElectionLeavesTheActiveOneRunning() throws Exception {
        admin("/api/admin/elections", "{\"title\":\"Next\"}").andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("UPCOMING"));
        createVoter("VOTER1");
        mvc.perform(asVoter("VOTER1", get("/api/elections/active"))).andExpect(jsonPath("$[0].id").value(electionId));
    }

    @Test
    void fullLifecycle() throws Exception {
        admin("/api/admin/elections/" + electionId + "/end", "").andExpect(status().isOk());
        long id = electionId + 1;
        admin("/api/admin/elections", "{\"title\":\"Next\"}").andExpect(jsonPath("$.id").value(id));
        String base = "/api/admin/elections/" + id;
        admin(base + "/start", "").andExpect(status().isConflict());
        admin(base + "/parties", "{\"partyName\":\"Green\",\"symbol\":\"Leaf\"}").andExpect(status().isCreated());
        admin(base + "/parties", "{\"partyName\":\"green\"}").andExpect(status().isConflict());
        long party = jdbc.queryForObject("SELECT id FROM party WHERE election_id = ?", Long.class, id);
        admin(base + "/candidates", "{\"name\":\"Devi\",\"partyId\":" + party + ",\"constituencyId\":" + north + "}").andExpect(status().isCreated());
        admin(base + "/candidates", "{\"name\":\"Eshan\",\"partyId\":" + party + ",\"constituencyId\":" + north + "}").andExpect(status().isCreated());
        admin(base + "/candidates", "{\"name\":\"Wrong\",\"partyId\":1,\"constituencyId\":" + north + "}").andExpect(status().isNotFound());
        admin(base + "/start", "").andExpect(jsonPath("$.status").value("ACTIVE"));
        admin(base + "/candidates", "{\"name\":\"Late\",\"partyId\":" + party + ",\"constituencyId\":" + north + "}").andExpect(status().isConflict());
        admin(base + "/end", "").andExpect(jsonPath("$.status").value("COMPLETED"));
        admin(base + "/end", "").andExpect(status().isConflict());
    }

    @Test
    void onlyOneElectionCanBeActive() throws Exception {
        long second = createElection("UPCOMING");
        createCandidate(second, "Farah");
        createCandidate(second, "Gopal");
        admin("/api/admin/elections/" + second + "/start", "").andExpect(status().isConflict());
    }

    @Test
    void resultsStayHiddenUntilTheElectionEnds() throws Exception {
        createVerifiedVoter("VOTER1");
        mvc.perform(vote("VOTER1", electionId, candidateB)).andExpect(status().isCreated());
        String results = "/api/admin/elections/" + electionId + "/results";
        mvc.perform(asAdmin(get(results))).andExpect(status().isConflict());
        mvc.perform(asVoter("VOTER1", get("/api/elections/{id}/candidates", electionId)))
                .andExpect(status().isOk()).andExpect(content().string(not(containsString("ote"))));

        admin("/api/admin/elections/" + electionId + "/end", "").andExpect(status().isOk());
        mvc.perform(asAdmin(get(results))).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalVotes").value(1))
                .andExpect(jsonPath("$.constituencies[0].candidates[0].name").value("Bala"));
        mvc.perform(asVoter("VOTER1", get(results))).andExpect(status().isForbidden());
    }

    @Test
    void votersSeeResultsAndTurnoutOnlyAfterTheElectionEnds() throws Exception {
        createVerifiedVoter("VOTER1");
        addToRoll("VOTER1", "Test Voter", north);
        addToRoll("VOTER2", "Someone Else", north);
        addToRoll("VOTER3", "Far Away", south);
        mvc.perform(vote("VOTER1", electionId, candidateB)).andExpect(status().isCreated());
        String results = "/api/elections/" + electionId + "/results";
        mvc.perform(asVoter("VOTER1", get(results))).andExpect(status().isConflict());
        mvc.perform(asVoter("VOTER1", get("/api/elections/completed"))).andExpect(jsonPath("$.length()").value(0));

        admin("/api/admin/elections/" + electionId + "/end", "").andExpect(status().isOk());
        addToRoll("LATE01", "Added Later", north);
        mvc.perform(asVoter("VOTER1", get("/api/elections/completed"))).andExpect(jsonPath("$[0].id").value(electionId));
        mvc.perform(asVoter("VOTER1", get(results))).andExpect(status().isOk())
                .andExpect(jsonPath("$.constituencies.length()").value(1))
                .andExpect(jsonPath("$.constituencies[0].state").value("Test State"))
                .andExpect(jsonPath("$.constituencies[0].totalVotes").value(1))
                .andExpect(jsonPath("$.constituencies[0].votersOnList").value(2))
                .andExpect(jsonPath("$.constituencies[0].candidates[0].name").value("Bala"));
    }

    @Test
    void rejectsInvalidElections() throws Exception {
        admin("/api/admin/elections", "{\"title\":\" \"}").andExpect(status().isBadRequest());
        admin("/api/admin/elections", "{\"title\":\"X\",\"startDate\":\"2027-02-01\",\"endDate\":\"2027-01-01\"}")
                .andExpect(status().isBadRequest());
        mvc.perform(asAdmin(get("/api/admin/elections/9999"))).andExpect(status().isNotFound());
        mvc.perform(asAdmin(get("/api/admin/elections/abc"))).andExpect(status().isBadRequest());
    }

    private ResultActions admin(String path, String body) throws Exception {
        return mvc.perform(asAdmin(post(path)).contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
