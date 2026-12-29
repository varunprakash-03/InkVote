package com.varun.voting;

import com.varun.voting.model.Role;
import com.varun.voting.security.JwtService;
import com.varun.voting.service.AiFaceClient;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** Runs against a real PostgreSQL, because the locks and constraints under test live in the database. */
@SpringBootTest(properties = {
        "app.jwt.secret=test-only-jwt-secret-0123456789abcdef",
        "app.ballot.hmac-key=test-only-ballot-key-0123456789abcdef",
        "app.admin.password=test-only-admin-password"})
@AutoConfigureMockMvc
@Import(IntegrationTest.Database.class)
abstract class IntegrationTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class Database {
        @Bean
        @ServiceConnection
        PostgreSQLContainer postgres() {
            return new PostgreSQLContainer("postgres:17");
        }
    }

    @Autowired
    MockMvc mvc;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    JwtService jwtService;
    @MockitoBean
    AiFaceClient aiFaceClient;

    long north;
    long south;
    long electionId;
    long candidateA;
    long candidateB;

    @BeforeEach
    void resetData() {
        jdbc.execute("TRUNCATE ballot, participation, candidate, party, election, election_electorate, stored_image, "
                + "voter_roll_entry RESTART IDENTITY CASCADE");
        jdbc.update("DELETE FROM voter WHERE role = 'VOTER'");
        jdbc.update("DELETE FROM constituency");
        north = createConstituency("North");
        south = createConstituency("South");
        electionId = createElection("ACTIVE");
        candidateA = createCandidate(electionId, "Asha");
        candidateB = createCandidate(electionId, "Bala");
    }

    long createElection(String status) {
        return jdbc.queryForObject("INSERT INTO election (title, status, chain_head) VALUES ('Council', ?, ?) RETURNING id",
                Long.class, status, "0".repeat(64));
    }

    long createConstituency(String name) {
        return jdbc.queryForObject("INSERT INTO constituency (state, name) VALUES ('Test State', ?) RETURNING id", Long.class, name);
    }

    /** Everyone lives and stands in North unless a test says otherwise. */
    long createCandidate(long election, String name) {
        return createCandidate(election, name, north);
    }

    long createCandidate(long election, String name, long constituency) {
        long party = jdbc.queryForObject("INSERT INTO party (party_name, election_id) VALUES (?, ?) RETURNING id",
                Long.class, "Party of " + name, election);
        return jdbc.queryForObject(
                "INSERT INTO candidate (candidate_name, election_id, party_id, constituency_id) "
                        + "VALUES (?, ?, ?, ?) RETURNING id",
                Long.class, name, election, party, constituency);
    }

    void addToRoll(String voterId, String name, long constituency) {
        jdbc.update("INSERT INTO voter_roll_entry (voter_id, full_name, constituency_id) VALUES (?, ?, ?)",
                voterId, name, constituency);
    }

    /** A voter whose face is registered but not verified. */
    void createVoter(String voterId) {
        jdbc.update("INSERT INTO voter (full_name, voter_id, password, role, face_embedding, constituency_id) "
                + "VALUES ('Test Voter', ?, 'x', 'VOTER', '[0.1]', ?)", voterId, north);
    }

    void createVerifiedVoter(String voterId) {
        createVoter(voterId);
        setVerifiedUntil(voterId, "now() + interval '2 minutes'");
    }

    void setVerifiedUntil(String voterId, String sqlExpression) {
        jdbc.update("UPDATE voter SET face_verified_until = " + sqlExpression + " WHERE voter_id = ?", voterId);
    }

    MockHttpServletRequestBuilder asVoter(String voterId, MockHttpServletRequestBuilder request) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtService.generateToken(voterId, Role.VOTER));
    }

    MockHttpServletRequestBuilder asAdmin(MockHttpServletRequestBuilder request) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtService.generateToken("ADMIN001", Role.ADMIN));
    }

    MockHttpServletRequestBuilder vote(String voterId, long election, long candidate) {
        return asVoter(voterId, post("/api/elections/{id}/votes", election))
                .contentType(MediaType.APPLICATION_JSON).content("{\"candidateId\":" + candidate + "}");
    }

    long count(String sql, Object... args) {
        return jdbc.queryForObject("SELECT count(*) FROM " + sql, Long.class, args);
    }
}
