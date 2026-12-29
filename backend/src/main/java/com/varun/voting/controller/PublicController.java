package com.varun.voting.controller;

import com.varun.voting.dto.ConstituencyResponse;
import com.varun.voting.model.StoredImage;
import com.varun.voting.service.ElectionService;
import com.varun.voting.service.ImageService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

/** Open without a login: the registration form needs constituencies, and img tags cannot send a token. */
@RestController
@RequestMapping("/api/public")
@RequiredArgsConstructor
public class PublicController {

    private final ElectionService electionService;
    private final ImageService imageService;

    @GetMapping("/constituencies")
    List<ConstituencyResponse> constituencies() {
        return electionService.constituencies();
    }

    @GetMapping("/images/{id}")
    ResponseEntity<byte[]> image(@PathVariable UUID id) {
        StoredImage image = imageService.find(id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(image.getContentType()))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
                .body(image.getData());
    }
}
