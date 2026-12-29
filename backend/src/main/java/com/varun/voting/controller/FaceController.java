package com.varun.voting.controller;

import com.varun.voting.dto.FaceVerificationResponse;
import com.varun.voting.dto.MessageResponse;
import com.varun.voting.exception.ApiException;
import com.varun.voting.service.FaceService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.security.Principal;
import java.util.Set;

@RestController
@RequestMapping("/api/face")
@RequiredArgsConstructor
public class FaceController {

    private static final Set<String> IMAGE_TYPES = Set.of(MediaType.IMAGE_JPEG_VALUE, MediaType.IMAGE_PNG_VALUE);

    private final FaceService faceService;

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    MessageResponse register(@RequestParam MultipartFile image, Principal principal) throws IOException {
        faceService.register(principal.getName(), read(image));
        return new MessageResponse("Face registered successfully");
    }

    @PostMapping("/verify")
    FaceVerificationResponse verify(@RequestParam MultipartFile image, Principal principal) throws IOException {
        return faceService.verify(principal.getName(), read(image));
    }

    private static byte[] read(MultipartFile image) throws IOException {
        if (image.isEmpty() || !IMAGE_TYPES.contains(image.getContentType())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Upload a JPEG or PNG image");
        }
        return image.getBytes();
    }
}
