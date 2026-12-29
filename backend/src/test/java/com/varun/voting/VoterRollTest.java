package com.varun.voting;

import com.varun.voting.model.Role;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class VoterRollTest extends IntegrationTest {

    private static final String HEADER = "voter_id,full_name,state,constituency\n";

    @Test
    void onlyPeopleOnTheListCanRegisterAndOnlyOnce() throws Exception {
        addToRoll("TN001", "R. Devi", north);
        register("TN999", "R. Devi", north, 403);
        register("TN001", "Someone Else", north, 403);
        register("TN001", "R. Devi", south, 403);
        assertThat(count("voter WHERE role = 'VOTER'")).isZero();

        register("tn001", " r  devi ", north, 201);
        register("TN001", "R. Devi", north, 409);
        assertThat(count("voter WHERE voter_id = 'TN001' AND full_name = 'R. Devi' AND constituency_id = ?", north))
                .isEqualTo(1);
        for (String typed : new String[]{"TN001", "tn001"}) {
            mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"voterId\":\"" + typed + "\",\"password\":\"password1\"}")).andExpect(status().isOk());
        }
    }

    @Test
    void anOldAccountInSmallLettersBlocksASecondOne() throws Exception {
        createVoter("old1");
        addToRoll("OLD1", "Test Voter", north);
        register("OLD1", "Test Voter", north, 409);
    }

    @Test
    void importAddsUpdatesAndLeavesTheRest() throws Exception {
        importCsv("\uFEFF" + HEADER + "tn001,\"Devi, R\",Test State,North\nTN002,Kumar,test state,SOUTH\n\n")
                .andExpect(status().isOk()).andExpect(jsonPath("$.added").value(2));
        importCsv("Constituency,State,Full_Name,Voter_ID\r\nNorth,Test State,\"Devi, R\",TN001\r\n"
                + "North,Test State,Kumar,TN002\r\nNorth,Test State,Anbu,TN003\r\n")
                .andExpect(jsonPath("$.added").value(1))
                .andExpect(jsonPath("$.updated").value(1))
                .andExpect(jsonPath("$.unchanged").value(1));
        search("dev").andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].voterId").value("TN001"))
                .andExpect(jsonPath("$[0].registered").value(false));
        search("").andExpect(jsonPath("$.length()").value(3));
    }

    @Test
    void oneBadRowStopsTheWholeImport() throws Exception {
        importCsv(HEADER + "TN001,Devi,Test State,North\nTN002,Kumar,Test State,Nowhere\nTN001,Devi,Test State,North\n"
                + "x,Short,Test State,North\nTN004,Missing\n")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("Line 3: add the constituency Nowhere")))
                .andExpect(jsonPath("$.detail", containsString("Line 4: TN001 is in the file twice")))
                .andExpect(jsonPath("$.detail", containsString("Line 5")))
                .andExpect(jsonPath("$.detail", containsString("Line 6: wrong number of columns")));
        assertThat(count("voter_roll_entry")).isZero();
        importCsv("name,id\nA,B\n").andExpect(jsonPath("$.detail", containsString("voter_id, full_name")));
        importCsv("").andExpect(status().isBadRequest());
        importCsv(HEADER).andExpect(status().isBadRequest());
        importCsv(HEADER + "\"unclosed").andExpect(status().isBadRequest());
        importBytes(new byte[]{(byte) 0xE9, (byte) 0x20}).andExpect(jsonPath("$.detail", containsString("UTF-8")));
    }

    @Test
    void registeredVotersCannotBeChangedOrRemoved() throws Exception {
        createVoter("TN001");
        addToRoll("TN001", "Test Voter", north);
        addToRoll("TN002", "Not Yet", north);
        importCsv(HEADER + "TN002,New Name,Test State,North\nTN001,Test Voter,Test State,South\n")
                .andExpect(status().isBadRequest());
        assertThat(count("voter_roll_entry WHERE full_name = 'Not Yet'")).isEqualTo(1);
        remove("TN001").andExpect(status().isConflict());
        remove("TN002").andExpect(status().isNoContent());
        assertThat(count("voter_roll_entry")).isEqualTo(1);
    }

    @Test
    void adminsAddOnePersonAndVotersCannotReadTheList() throws Exception {
        String body = "{\"voterId\":\"tn7_a\",\"fullName\":\"Mani\",\"constituencyId\":" + north + "}";
        for (int expected : new int[]{201, 409}) {
            mvc.perform(asAdmin(post("/api/admin/voter-roll")).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().is(expected));
        }
        mvc.perform(asVoter("VOTER1", get("/api/admin/voter-roll"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/voter-roll")).andExpect(status().isUnauthorized());
    }

    private void register(String voterId, String name, long constituency, int expected) throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"" + name + "\",\"voterId\":\"" + voterId
                                + "\",\"password\":\"password1\",\"constituencyId\":" + constituency + "}"))
                .andExpect(status().is(expected));
    }

    private ResultActions search(String text) throws Exception {
        return mvc.perform(asAdmin(get("/api/admin/voter-roll").param("search", text))).andExpect(status().isOk());
    }

    private ResultActions remove(String voterId) throws Exception {
        long id = jdbc.queryForObject("SELECT id FROM voter_roll_entry WHERE voter_id = ?", Long.class, voterId);
        return mvc.perform(asAdmin(delete("/api/admin/voter-roll/{id}", id)));
    }

    private ResultActions importCsv(String text) throws Exception {
        return importBytes(text.getBytes(StandardCharsets.UTF_8));
    }

    private ResultActions importBytes(byte[] data) throws Exception {
        var request = MockMvcRequestBuilders.multipart("/api/admin/voter-roll/import")
                .file(new MockMultipartFile("file", "voters.csv", "text/csv", data));
        request.header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtService.generateToken("ADMIN001", Role.ADMIN));
        return mvc.perform(request);
    }
}
