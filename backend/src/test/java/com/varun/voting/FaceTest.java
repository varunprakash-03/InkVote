package com.varun.voting;

import com.varun.voting.exception.ApiException;
import com.varun.voting.model.LivenessStep;
import com.varun.voting.model.Role;
import com.varun.voting.service.AiFaceClient.LiveResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class FaceTest extends IntegrationTest {

    @BeforeEach
    void voter() {
        createVoter("VOTER1");
    }

    @Test
    void storesOnlyTheEmbeddingAndOnlyOnce() throws Exception {
        jdbc.update("UPDATE voter SET face_embedding = NULL");
        when(aiFaceClient.createEmbedding(any())).thenReturn("[0.5, 0.25]");
        challenge().andExpect(status().isConflict());
        register("image/jpeg").andExpect(status().isCreated());
        register("image/jpeg").andExpect(status().isConflict());
        assertThat(jdbc.queryForObject("SELECT face_embedding FROM voter WHERE voter_id = 'VOTER1'", String.class))
                .isEqualTo("[0.5, 0.25]");
        assertThat(jdbc.queryForList("SELECT data_type FROM information_schema.columns WHERE table_name = 'voter'",
                String.class)).doesNotContain("bytea", "oid");
    }

    @RepeatedTest(20)
    void stepsAlwaysNeedAMove() {
        List<LivenessStep> steps = LivenessStep.randomSequence();
        assertThat(steps).hasSize(3);
        assertThat(steps.getFirst()).isNotEqualTo(LivenessStep.CENTER);
        assertThat(steps.get(1)).isNotIn(steps.get(0), steps.get(2));
    }

    @Test
    void theFaceServiceGetsTheStepsThatWereAskedFor() throws Exception {
        answer(true, null);
        challenge().andExpect(status().isOk()).andExpect(jsonPath("$.steps.length()").value(3));
        List<LivenessStep> asked = List.of(jdbc.queryForObject("SELECT liveness_steps FROM voter WHERE voter_id = 'VOTER1'",
                String.class).split(",")).stream().map(LivenessStep::valueOf).toList();
        verifyFace(4).andExpect(jsonPath("$.verified").value(true));
        verify(aiFaceClient).verifyLive(argThat(frames -> frames.size() == 4), eq(asked), eq("[0.1]"));
    }

    @Test
    void aCheckIsNeededWorksOnceAndExpires() throws Exception {
        answer(true, null);
        verifyFace(4).andExpect(status().isConflict());

        challenge();
        jdbc.update("UPDATE voter SET liveness_expires_at = now() - interval '1 second'");
        verifyFace(4).andExpect(status().isConflict());
        verify(aiFaceClient, never()).verifyLive(any(), any(), any());

        challenge();
        verifyFace(2).andExpect(status().isBadRequest());
        verifyFace(4).andExpect(status().isOk());
        verifyFace(4).andExpect(status().isConflict());
    }

    @Test
    void askingForNewStepsUsesUpAttempts() throws Exception {
        String first = steps();
        assertThat(steps()).as("an open check is not replaced").isEqualTo(first);
        assertThat(failedAttempts()).isEqualTo(1);
        for (int i = 0; i < 4; i++) {
            jdbc.update("UPDATE voter SET liveness_expires_at = now() - interval '1 second'");
            challenge().andExpect(status().isOk());
        }
        jdbc.update("UPDATE voter SET liveness_expires_at = now() - interval '1 second'");
        challenge().andExpect(status().isLocked());
    }

    @Test
    void locksAfterFiveFailuresEvenForTheRightFace() throws Exception {
        answer(false, "WRONG_TURN");
        for (int left = 4; left >= 0; left--) {
            challenge().andExpect(status().isOk());
            verifyFace(4).andExpect(status().isOk())
                    .andExpect(jsonPath("$.verified").value(false))
                    .andExpect(jsonPath("$.reason").value("WRONG_TURN"))
                    .andExpect(jsonPath("$.attemptsRemaining").value(left));
        }
        answer(true, null);
        challenge().andExpect(status().isLocked());
        verifyFace(4).andExpect(status().isConflict());

        jdbc.update("UPDATE voter SET face_locked_until = now() - interval '1 second'");
        challenge().andExpect(status().isOk());
        verifyFace(4).andExpect(status().isOk()).andExpect(jsonPath("$.verified").value(true));
        assertThat(failedAttempts()).isZero();
    }

    @Test
    void theLastAttemptCanStillSucceed() throws Exception {
        jdbc.update("UPDATE voter SET failed_face_attempts = 4");
        answer(true, null);
        challenge().andExpect(status().isOk());
        verifyFace(4).andExpect(jsonPath("$.verified").value(true));
        assertThat(count("voter WHERE voter_id = 'VOTER1' AND face_locked_until IS NULL")).isEqualTo(1);
    }

    @Test
    void expiredLockGivesAFreshSetOfAttempts() throws Exception {
        jdbc.update("UPDATE voter SET failed_face_attempts = 5, face_locked_until = now() - interval '1 second'");
        answer(false, "NOT_MATCHED");
        challenge();
        verifyFace(4).andExpect(jsonPath("$.attemptsRemaining").value(4));
    }

    @Test
    void aiOutageDoesNotUseUpAttempts() throws Exception {
        when(aiFaceClient.verifyLive(any(), any(), any()))
                .thenThrow(new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "down"));
        for (int i = 0; i < 7; i++) {
            challenge().andExpect(status().isOk());
            verifyFace(4).andExpect(status().isServiceUnavailable());
        }
        assertThat(failedAttempts()).isZero();
    }

    @Test
    void verifiedFaceAllowsOneVote() throws Exception {
        answer(true, null);
        challenge();
        verifyFace(4).andExpect(jsonPath("$.verifiedUntil").exists());
        mvc.perform(vote("VOTER1", electionId, candidateA)).andExpect(status().isCreated());
    }

    @Test
    void rejectsNonImagesAndAdminCanResetAFace() throws Exception {
        challenge();
        mvc.perform(upload("/api/face/verify", "frames", "text/plain", 4)).andExpect(status().isBadRequest());
        mvc.perform(asAdmin(delete("/api/admin/voters/VOTER1/face"))).andExpect(status().isNoContent());
        mvc.perform(asAdmin(delete("/api/admin/voters/NOBODY/face"))).andExpect(status().isNotFound());
        verifyFace(4).andExpect(status().isConflict());
        challenge().andExpect(status().isConflict());
    }

    private void answer(boolean verified, String reason) {
        when(aiFaceClient.verifyLive(any(), any(), any())).thenReturn(new LiveResult(verified, reason));
    }

    private int failedAttempts() {
        return jdbc.queryForObject("SELECT failed_face_attempts FROM voter WHERE voter_id = 'VOTER1'", Integer.class);
    }

    private String steps() throws Exception {
        return challenge().andExpect(status().isOk()).andReturn().getResponse().getContentAsString()
                .replaceAll(".*(\\[.*]).*", "$1");
    }

    private ResultActions challenge() throws Exception {
        return mvc.perform(asVoter("VOTER1", post("/api/face/challenge")));
    }

    private ResultActions verifyFace(int frames) throws Exception {
        return mvc.perform(upload("/api/face/verify", "frames", "image/jpeg", frames));
    }

    private ResultActions register(String type) throws Exception {
        return mvc.perform(upload("/api/face/register", "image", type, 1));
    }

    private org.springframework.test.web.servlet.RequestBuilder upload(String path, String field, String type, int files) {
        var request = MockMvcRequestBuilders.multipart(path);
        for (int i = 0; i < files; i++) {
            request.file(new MockMultipartFile(field, "face.jpg", type, new byte[]{1, 2, 3}));
        }
        request.header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtService.generateToken("VOTER1", Role.VOTER));
        return request;
    }
}
