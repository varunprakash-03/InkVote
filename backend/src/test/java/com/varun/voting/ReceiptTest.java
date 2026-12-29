package com.varun.voting;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ReceiptTest extends IntegrationTest {

    private String code;

    @BeforeEach
    void voteOnce() throws Exception {
        createVerifiedVoter("VOTER1");
        String body = mvc.perform(vote("VOTER1", electionId, candidateA)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        code = body.replaceAll(".*\"receipt\":\"([^\"]+)\".*", "$1");
    }

    @Test
    void anyoneWithTheCodeSeesThatTheBallotCountsButNotTheChoice() throws Exception {
        assertThat(code).matches("([0-9A-HJKMNP-TV-Z]{4}-){4}[0-9A-HJKMNP-TV-Z]{4}");
        check(code).andExpect(jsonPath("$.status").value("COUNTED"))
                .andExpect(jsonPath("$.electionTitle").value("Council"))
                .andExpect(content().string(not(containsString("Asha"))));
        check(code.toLowerCase().replace("-", " ").replace('0', 'o').replace('1', 'l'))
                .andExpect(jsonPath("$.status").value("COUNTED"));
        check("0000-0000-0000-0000-0000").andExpect(jsonPath("$.status").value("NOT_FOUND"));
    }

    @Test
    void aChangedOrDeletedBallotIsNoticed() throws Exception {
        jdbc.update("UPDATE ballot SET candidate_id = ?", candidateB);
        check(code).andExpect(jsonPath("$.status").value("CHANGED"));
        jdbc.update("DELETE FROM ballot");
        check(code).andExpect(jsonPath("$.status").value("NOT_FOUND"));
    }

    @Test
    void auditCoversReceiptsSoTheyCannotBeSwapped() throws Exception {
        audit(true);
        jdbc.update("UPDATE ballot SET receipt_hash = NULL");
        audit(false);
    }

    @Test
    void theCodeItselfIsNotStored() {
        String stored = jdbc.queryForObject("SELECT ballot::text FROM ballot", String.class);
        assertThat(stored).doesNotContain(code).doesNotContain(code.replace("-", ""));
    }

    private ResultActions check(String receipt) throws Exception {
        return mvc.perform(post("/api/public/receipts/check").contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"" + receipt + "\"}")).andExpect(status().isOk());
    }

    private void audit(boolean valid) throws Exception {
        mvc.perform(asAdmin(get("/api/admin/elections/{id}/audit", electionId)))
                .andExpect(jsonPath("$.valid").value(valid));
    }
}
