package com.varun.voting;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;

import java.util.Date;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SecurityTest extends IntegrationTest {

    @ParameterizedTest
    @ValueSource(strings = {"/api/voter/status", "/api/elections/active", "/api/admin/stats", "/not-an-api"})
    void noTokenGets401(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.detail").exists());
    }

    @Test
    void forgedAndExpiredTokensGet401() throws Exception {
        String forged = token("another-secret-that-is-long-enough-000", 60_000);
        String expired = token("test-only-jwt-secret-0123456789abcdef", -60_000);
        for (String token : new String[]{forged, expired, "garbage"}) {
            mvc.perform(get("/api/admin/stats").header("Authorization", "Bearer " + token))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Test
    void voterCannotUseAdminEndpoints() throws Exception {
        createVoter("VOTER1");
        mvc.perform(asVoter("VOTER1", get("/api/admin/stats"))).andExpect(status().isForbidden());
        mvc.perform(asVoter("VOTER1", post("/api/admin/elections/{id}/end", electionId)))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCannotVoteAndUnknownPathsAreDenied() throws Exception {
        mvc.perform(asAdmin(get("/api/voter/status"))).andExpect(status().isForbidden());
        mvc.perform(asAdmin(get("/not-an-api"))).andExpect(status().isForbidden());
    }

    @Test
    void registerThenLogin() throws Exception {
        addToRoll("RAVI01", "Ravi", north);
        json("/api/auth/register", "{\"fullName\":\"Ravi\",\"voterId\":\"RAVI01\",\"password\":\"password1\",\"constituencyId\":" + north + "}", 201);
        json("/api/auth/register", "{\"fullName\":\"Ravi\",\"voterId\":\"RAVI01\",\"password\":\"password1\",\"constituencyId\":" + north + "}", 409);
        json("/api/auth/login", "{\"voterId\":\"RAVI01\",\"password\":\"password1\"}", 200)
                .andExpect(jsonPath("$.token").exists()).andExpect(jsonPath("$.role").value("VOTER"));
        json("/api/auth/login", "{\"voterId\":\"RAVI01\",\"password\":\"wrong\"}", 401);
        json("/api/auth/login", "{\"voterId\":\"NOBODY\",\"password\":\"wrong\"}", 401);
    }

    @Test
    void invalidBodyListsTheBadFields() throws Exception {
        json("/api/auth/register", "{\"fullName\":\"\",\"voterId\":\"a b\",\"password\":\"short\"}", 400)
                .andExpect(jsonPath("$.errors.fullName").exists())
                .andExpect(jsonPath("$.errors.voterId").exists())
                .andExpect(jsonPath("$.errors.password").exists());
    }

    private org.springframework.test.web.servlet.ResultActions json(String path, String body, int status)
            throws Exception {
        return mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().is(status));
    }

    private static String token(String secret, long ttlMillis) {
        return Jwts.builder().setSubject("ADMIN001").claim("role", "ADMIN")
                .setExpiration(new Date(System.currentTimeMillis() + ttlMillis))
                .signWith(Keys.hmacShaKeyFor(secret.getBytes())).compact();
    }
}
