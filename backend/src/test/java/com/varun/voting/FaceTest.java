package com.varun.voting;

import com.varun.voting.exception.ApiException;
import com.varun.voting.model.Role;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class FaceTest extends IntegrationTest {

    @Test
    void storesOnlyTheEmbeddingAndOnlyOnce() throws Exception {
        createVoter("VOTER1");
        jdbc.update("UPDATE voter SET face_embedding = NULL");
        when(aiFaceClient.createEmbedding(any())).thenReturn("[0.5, 0.25]");
        send("register", "image/jpeg").andExpect(status().isCreated());
        send("register", "image/jpeg").andExpect(status().isConflict());
        assertThat(jdbc.queryForObject("SELECT face_embedding FROM voter WHERE voter_id = 'VOTER1'", String.class))
                .isEqualTo("[0.5, 0.25]");
        assertThat(jdbc.queryForList("SELECT data_type FROM information_schema.columns WHERE table_name = 'voter'",
                String.class)).doesNotContain("bytea", "oid");
    }

    @Test
    void locksAfterFiveFailuresEvenForTheRightFace() throws Exception {
        createVoter("VOTER1");
        when(aiFaceClient.matches(any(), any())).thenReturn(false);
        for (int left = 4; left >= 0; left--) {
            send("verify", "image/jpeg").andExpect(status().isOk())
                    .andExpect(jsonPath("$.verified").value(false))
                    .andExpect(jsonPath("$.attemptsRemaining").value(left));
        }
        when(aiFaceClient.matches(any(), any())).thenReturn(true);
        send("verify", "image/jpeg").andExpect(status().isLocked());
        verify(aiFaceClient, times(5)).matches(any(), any());

        jdbc.update("UPDATE voter SET face_locked_until = now() - interval '1 second'");
        send("verify", "image/jpeg").andExpect(status().isOk()).andExpect(jsonPath("$.verified").value(true));
    }

    @Test
    void expiredLockGivesAFreshSetOfAttempts() throws Exception {
        createVoter("VOTER1");
        jdbc.update("UPDATE voter SET failed_face_attempts = 5, face_locked_until = now() - interval '1 second'");
        when(aiFaceClient.matches(any(), any())).thenReturn(false);
        send("verify", "image/jpeg").andExpect(jsonPath("$.attemptsRemaining").value(4));
    }

    @Test
    void aiOutageDoesNotUseUpAttempts() throws Exception {
        createVoter("VOTER1");
        when(aiFaceClient.matches(any(), any()))
                .thenThrow(new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "down"));
        for (int i = 0; i < 7; i++) {
            send("verify", "image/jpeg").andExpect(status().isServiceUnavailable());
        }
        assertThat(jdbc.queryForObject("SELECT failed_face_attempts FROM voter WHERE voter_id = 'VOTER1'",
                Integer.class)).isZero();
    }

    @Test
    void verifiedFaceAllowsOneVote() throws Exception {
        createVoter("VOTER1");
        when(aiFaceClient.matches(any(), any())).thenReturn(true);
        send("verify", "image/jpeg").andExpect(jsonPath("$.verifiedUntil").exists());
        mvc.perform(vote("VOTER1", electionId, candidateA)).andExpect(status().isCreated());
    }

    @Test
    void rejectsNonImagesAndAdminCanResetAFace() throws Exception {
        createVoter("VOTER1");
        send("verify", "text/plain").andExpect(status().isBadRequest());
        mvc.perform(asAdmin(delete("/api/admin/voters/VOTER1/face"))).andExpect(status().isNoContent());
        mvc.perform(asAdmin(delete("/api/admin/voters/NOBODY/face"))).andExpect(status().isNotFound());
        send("verify", "image/jpeg").andExpect(status().isConflict());
    }

    private ResultActions send(String action, String type) throws Exception {
        var file = new MockMultipartFile("image", "face.jpg", type, new byte[]{1, 2, 3});
        var request = MockMvcRequestBuilders.multipart("/api/face/" + action).file(file);
        request.header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtService.generateToken("VOTER1", Role.VOTER));
        return mvc.perform(request);
    }
}
