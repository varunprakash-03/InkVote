package com.varun.voting;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import javax.imageio.ImageIO;
import javax.sql.DataSource;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CandidateProfileTest extends IntegrationTest {

    @Autowired
    DataSource dataSource;

    @Test
    void votersSeeAndVoteOnlyInTheirOwnConstituency() throws Exception {
        long southern = createCandidate(electionId, "Selvi", south);
        createVerifiedVoter("VOTER1");
        mvc.perform(asVoter("VOTER1", get("/api/elections/{id}/candidates", electionId)))
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].constituency.name").value("North"));
        mvc.perform(vote("VOTER1", electionId, southern)).andExpect(status().isForbidden());
        assertThat(count("ballot")).isZero();
        mvc.perform(vote("VOTER1", electionId, candidateA)).andExpect(status().isCreated());
    }

    @Test
    void profileCanBeAddedChangedAndRemovedUntilTheElectionStarts() throws Exception {
        long upcoming = createElection("UPCOMING");
        String base = "/api/admin/elections/" + upcoming;
        String image = upload(png(BufferedImage.TYPE_INT_RGB, 20)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString().replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");
        send(HttpMethod.POST, base + "/parties", "{\"partyName\":\"Unity\",\"symbol\":\"Lamp\",\"leaderName\":\"R. Devi\","
                + "\"symbolImageId\":\"" + image + "\"}")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.leaderName").value("R. Devi"));
        long party = jdbc.queryForObject("SELECT max(id) FROM party", Long.class);

        send(HttpMethod.POST, base + "/candidates", candidate(party, image, """
                {"office":"Ward member","startYear":2015,"endYear":2020,"workDone":"Built a library"},
                {"office":"Mayor","startYear":2021}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.photoId").value(image))
                .andExpect(jsonPath("$.party.leaderName").value("R. Devi"))
                .andExpect(jsonPath("$.terms[0].office").value("Mayor"))
                .andExpect(jsonPath("$.terms[1].workDone").value("Built a library"));
        String path = base + "/candidates/" + jdbc.queryForObject("SELECT max(id) FROM candidate", Long.class);

        send(HttpMethod.PUT, path, candidate(party, image, "{\"office\":\"Mayor\",\"startYear\":2021}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.terms", hasSize(1)));
        send(HttpMethod.PUT, path, candidate(party, image, "{\"office\":\"Mayor\",\"startYear\":2021,\"endYear\":2019}"))
                .andExpect(status().isBadRequest());
        send(HttpMethod.PUT, path, candidate(party, "00000000-0000-0000-0000-000000000000", ""))
                .andExpect(status().isNotFound());

        jdbc.update("UPDATE election SET status = 'COMPLETED' WHERE id = ?", upcoming);
        send(HttpMethod.PUT, path, candidate(party, image, "")).andExpect(status().isConflict());
        send(HttpMethod.DELETE, path, "").andExpect(status().isConflict());
        jdbc.update("UPDATE election SET status = 'UPCOMING' WHERE id = ?", upcoming);
        send(HttpMethod.DELETE, path, "").andExpect(status().isNoContent());
        assertThat(count("candidate_term")).isZero();
    }

    @Test
    void everyConstituencyNeedsTwoCandidatesToStart() throws Exception {
        jdbc.update("UPDATE election SET status = 'COMPLETED'");
        long upcoming = createElection("UPCOMING");
        createCandidate(upcoming, "One", north);
        createCandidate(upcoming, "Two", north);
        createCandidate(upcoming, "Three", south);
        String start = "/api/admin/elections/" + upcoming + "/start";
        send(HttpMethod.POST, start, "").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("South")));
        createCandidate(upcoming, "Four", south);
        long sameName = jdbc.queryForObject(
                "INSERT INTO constituency (state, name) VALUES ('Kerala', 'North') RETURNING id", Long.class);
        createCandidate(upcoming, "Five", sameName);
        send(HttpMethod.POST, start, "").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("North (Kerala)")));
        createCandidate(upcoming, "Six", sameName);
        send(HttpMethod.POST, start, "").andExpect(status().isOk());
    }

    @Test
    void resultsAreSplitByConstituency() throws Exception {
        long southern = createCandidate(electionId, "Selvi", south);
        createVerifiedVoter("VOTER1");
        createVerifiedVoter("VOTER2");
        jdbc.update("UPDATE voter SET constituency_id = ? WHERE voter_id = 'VOTER2'", south);
        mvc.perform(vote("VOTER1", electionId, candidateB)).andExpect(status().isCreated());
        mvc.perform(vote("VOTER2", electionId, southern)).andExpect(status().isCreated());
        jdbc.update("UPDATE election SET status = 'COMPLETED'");
        mvc.perform(asAdmin(get("/api/admin/elections/{id}/results", electionId)))
                .andExpect(jsonPath("$.totalVotes").value(2))
                .andExpect(jsonPath("$.constituencies[0].name").value("North"))
                .andExpect(jsonPath("$.constituencies[0].totalVotes").value(1))
                .andExpect(jsonPath("$.constituencies[0].candidates[0].name").value("Bala"))
                .andExpect(jsonPath("$.constituencies[1].candidates[0].name").value("Selvi"));
    }

    @Test
    void uploadsAreReencodedAndPublic() throws Exception {
        byte[] original = png(BufferedImage.TYPE_INT_ARGB, 1500);
        byte[] secret = "GPS 13.08N 80.27E".getBytes(StandardCharsets.UTF_8);
        byte[] withExtra = java.util.Arrays.copyOf(original, original.length + secret.length);
        System.arraycopy(secret, 0, withExtra, original.length, secret.length);
        upload(withExtra).andExpect(status().isCreated());

        String id = jdbc.queryForObject("SELECT id::text FROM stored_image", String.class);
        byte[] served = mvc.perform(get("/api/public/images/{id}", id)).andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "image/png"))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("immutable")))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(served, StandardCharsets.ISO_8859_1)).doesNotContain("GPS");
        assertThat(ImageIO.read(new ByteArrayInputStream(served)).getWidth()).isEqualTo(1000);
    }

    @Test
    void rejectsFilesThatAreNotImages() throws Exception {
        upload("<svg onload='alert(1)'/>".getBytes(StandardCharsets.UTF_8)).andExpect(status().isBadRequest());
        upload(new byte[0]).andExpect(status().isBadRequest());
        mvc.perform(get("/api/public/images/00000000-0000-0000-0000-000000000000")).andExpect(status().isNotFound());
    }

    @Test
    void constituenciesArePublicButOnlyAdminsAddThem() throws Exception {
        mvc.perform(get("/api/public/constituencies")).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(2)));
        send(HttpMethod.POST, "/api/admin/constituencies", "{\"state\":\"Kerala\",\"name\":\"East\"}").andExpect(status().isCreated());
        send(HttpMethod.POST, "/api/admin/constituencies", "{\"state\":\"kerala\",\"name\":\"east\"}").andExpect(status().isConflict());
        send(HttpMethod.POST, "/api/admin/constituencies", "{\"state\":\"Goa\",\"name\":\"East\"}").andExpect(status().isCreated());
        createVoter("VOTER1");
        mvc.perform(asVoter("VOTER1", MockMvcRequestBuilders.post("/api/admin/constituencies")))
                .andExpect(status().isForbidden());
    }

    @Test
    void migrationKeepsVotersAndCandidatesFromTheFirstVersion() {
        jdbc.execute("CREATE SCHEMA upgrade");
        try {
            flyway("1").migrate();
            jdbc.update("INSERT INTO upgrade.voter (full_name, voter_id, password, role) "
                    + "VALUES ('Old', 'OLD1', 'x', 'VOTER'), ('Boss', 'ADMIN9', 'x', 'ADMIN')");
            jdbc.update("INSERT INTO upgrade.election (title, status, chain_head) VALUES ('Old', 'ACTIVE', '0')");
            jdbc.update("INSERT INTO upgrade.party (party_name, election_id) SELECT 'P', id FROM upgrade.election");
            jdbc.update("INSERT INTO upgrade.candidate (candidate_name, election_id, party_id) "
                    + "SELECT 'C', election_id, id FROM upgrade.party");
            flyway("latest").migrate();
            assertThat(count("upgrade.voter v JOIN upgrade.candidate c ON c.constituency_id = v.constituency_id "
                    + "JOIN upgrade.constituency p ON p.id = c.constituency_id WHERE p.name = 'General'")).isEqualTo(1);
            assertThat(count("upgrade.voter_roll_entry WHERE voter_id = 'OLD1'")).isEqualTo(1);
            assertThat(count("upgrade.voter_roll_entry")).isEqualTo(1);
        } finally {
            jdbc.execute("DROP SCHEMA upgrade CASCADE");
        }
    }

    @Test
    void migrationGivesExistingConstituenciesTheirState() {
        jdbc.execute("CREATE SCHEMA upgrade");
        try {
            flyway("2").migrate();
            jdbc.update("INSERT INTO upgrade.constituency (name) VALUES ('coimbatore south'), ('Ward 7')");
            flyway("latest").migrate();
            assertThat(jdbc.queryForList("SELECT state || '/' || name FROM upgrade.constituency "
                    + "WHERE lower(name) IN ('coimbatore south', 'ward 7') ORDER BY id", String.class))
                    .containsExactly("Tamil Nadu/coimbatore south", "Other/Ward 7");
            assertThat(count("upgrade.constituency WHERE state = 'Tamil Nadu'")).isEqualTo(8);
        } finally {
            jdbc.execute("DROP SCHEMA upgrade CASCADE");
        }
    }

    private Flyway flyway(String target) {
        return Flyway.configure().dataSource(dataSource).schemas("upgrade").target(target).load();
    }

    private String candidate(long party, String photo, String terms) {
        return "{\"name\":\"Asha\",\"partyId\":" + party + ",\"constituencyId\":" + north + ",\"photoId\":\"" + photo
                + "\",\"manifesto\":\"Better roads\",\"biography\":\"Teacher\",\"terms\":[" + terms + "]}";
    }

    private ResultActions send(HttpMethod method, String path, String body) throws Exception {
        return mvc.perform(asAdmin(request(method, path)).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions upload(byte[] data) throws Exception {
        var request = MockMvcRequestBuilders.multipart("/api/admin/images")
                .file(new MockMultipartFile("image", "photo.png", "image/png", data));
        request.header(HttpHeaders.AUTHORIZATION, "Bearer "
                + jwtService.generateToken("ADMIN001", com.varun.voting.model.Role.ADMIN));
        return mvc.perform(request);
    }

    private static byte[] png(int type, int size) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(size, size, type), "png", out);
        return out.toByteArray();
    }
}
