package com.varun.voting;

import com.sun.net.httpserver.HttpServer;
import com.varun.voting.config.AppProperties;
import com.varun.voting.exception.ApiException;
import com.varun.voting.model.LivenessStep;
import com.varun.voting.service.AiFaceClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AiFaceClientTest {

    private HttpServer server;
    private AiFaceClient client;
    private volatile String received = "";

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.start();
        client = new AiFaceClient(new AppProperties(null, null, null, null,
                new AppProperties.Ai("http://127.0.0.1:" + server.getAddress().getPort(),
                        Duration.ofSeconds(1), Duration.ofMillis(300)), null));
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void readsTheEmbedding() {
        respond("/register-face", 200, "{\"embedding\":[0.5,-0.25],\"model\":\"x\"}", 0);
        assertThat(client.createEmbedding(new byte[]{1})).isEqualTo("[0.5, -0.25]");
    }

    @Test
    void sendsEveryFrameWithTheStepsAndTheStoredEmbedding() {
        respond("/verify-live", 200, "{\"verified\":false,\"reason\":\"WRONG_TURN\"}", 0);
        var result = client.verifyLive(List.of(new byte[]{1}, new byte[]{2}), List.of(LivenessStep.LEFT), "[0.5]");
        assertThat(result.verified()).isFalse();
        assertThat(result.reason()).isEqualTo("WRONG_TURN");
        assertThat(received.split("name=\"frames\"; filename=\"face.jpg\"", -1)).hasSize(3);
        assertThat(received).contains("name=\"steps\"", "LEFT", "name=\"stored_embedding\"", "[0.5]");
    }

    @Test
    void mapsFailures() {
        respond("/register-face", 422, "{\"detail\":\"No face\"}", 0);
        respond("/verify-live", 200, "{\"verified\":true}", 1500);
        assertThatThrownBy(() -> client.createEmbedding(new byte[]{1}))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getStatus().value()).isEqualTo(422));
        assertThatThrownBy(() -> client.verifyLive(List.of(new byte[]{1}), List.of(), "[0.5]"))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getStatus().value()).isEqualTo(503));
    }

    private void respond(String path, int status, String body, long delayMillis) {
        server.createContext(path, exchange -> {
            received = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            try {
                Thread.sleep(delayMillis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
    }
}
