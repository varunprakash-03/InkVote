package com.varun.voting.controller;

import jakarta.validation.Valid;
import com.varun.voting.dto.ConstituencyResponse;
import com.varun.voting.dto.ReceiptRequest;
import com.varun.voting.dto.ReceiptResponse;
import com.varun.voting.model.StoredImage;
import com.varun.voting.service.ElectionService;
import com.varun.voting.service.ImageService;
import com.varun.voting.service.ReceiptService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

/**
 * Open without a login: the registration form needs constituencies, img tags cannot send a token, and a voter
 * can check a receipt without telling the server who they are.
 */
@RestController
@RequestMapping("/api/public")
@RequiredArgsConstructor
public class PublicController {

    private final ElectionService electionService;
    private final ImageService imageService;
    private final ReceiptService receiptService;

    @GetMapping("/constituencies")
    List<ConstituencyResponse> constituencies() {
        return electionService.constituencies();
    }

    /** A POST, because codes in a URL would end up in server logs. */
    @PostMapping("/receipts/check")
    ReceiptResponse checkReceipt(@Valid @RequestBody ReceiptRequest request) {
        return receiptService.check(request.code());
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
