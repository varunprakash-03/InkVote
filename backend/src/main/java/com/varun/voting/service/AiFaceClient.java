package com.varun.voting.service;

import com.varun.voting.config.AppProperties;
import com.varun.voting.exception.ApiException;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.List;

/** HTTP client for the Python face service. */
@Component
public class AiFaceClient {

    private final RestClient restClient;

    public AiFaceClient(AppProperties properties) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(properties.ai().connectTimeout());
        factory.setReadTimeout(properties.ai().readTimeout());
        this.restClient = RestClient.builder()
                .baseUrl(properties.ai().baseUrl())
                .requestFactory(factory)
                .build();
    }

    /** Returns the embedding as a JSON array. */
    public String createEmbedding(byte[] image) {
        EmbeddingResult result = post("/register-face", form(image), EmbeddingResult.class);
        if (result.embedding() == null || result.embedding().isEmpty()) {
            throw unavailable();
        }
        return result.embedding().toString();
    }

    public boolean matches(byte[] image, String storedEmbedding) {
        MultiValueMap<String, Object> form = form(image);
        form.add("stored_embedding", storedEmbedding);
        return post("/verify-face", form, MatchResult.class).verified();
    }

    private <T> T post(String path, MultiValueMap<String, Object> form, Class<T> type) {
        try {
            T body = restClient.post().uri(path).contentType(MediaType.MULTIPART_FORM_DATA).body(form)
                    .retrieve().body(type);
            if (body == null) {
                throw unavailable();
            }
            return body;
        } catch (HttpClientErrorException.UnprocessableContent e) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT,
                    "Exactly one clear face must be visible. Improve the lighting and try again.");
        } catch (RestClientException e) {
            throw unavailable();
        }
    }

    private static MultiValueMap<String, Object> form(byte[] image) {
        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("image", new ByteArrayResource(image) {
            @Override
            public String getFilename() {
                return "face.jpg";
            }
        });
        return form;
    }

    private static ApiException unavailable() {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                "Face service is unavailable. Try again in a moment.");
    }

    record EmbeddingResult(List<Double> embedding) {
    }

    record MatchResult(boolean verified) {
    }
}
