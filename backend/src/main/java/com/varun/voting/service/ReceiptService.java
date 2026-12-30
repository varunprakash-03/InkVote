package com.varun.voting.service;

import com.varun.voting.dto.ReceiptResponse;
import com.varun.voting.dto.ReceiptResponse.Status;
import com.varun.voting.repository.BallotRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Locale;

/** Lets a voter check that their ballot is still in the count, without showing who it was for. */
@Service
@RequiredArgsConstructor
public class ReceiptService {

    /** No I, L, O or U, so a code copied by hand is hard to misread. */
    private static final String ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ";
    private static final int GROUPS = 5;
    private static final int GROUP_SIZE = 4;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final BallotRepository ballotRepository;
    private final BallotChain ballotChain;

    /** 100 random bits, such as 7K2M-9QXR-04TB-WE3H-PZ5N. */
    static String newCode() {
        StringBuilder code = new StringBuilder();
        for (int i = 0; i < GROUPS * GROUP_SIZE; i++) {
            if (i > 0 && i % GROUP_SIZE == 0) {
                code.append('-');
            }
            code.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return code.toString();
    }

    static String hash(String code) {
        String plain = code.toUpperCase(Locale.ROOT).replaceAll("[^0-9A-Z]", "")
                .replace('O', '0').replace('I', '1').replace('L', '1');
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(plain.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    @Transactional(readOnly = true)
    public ReceiptResponse check(String code) {
        return ballotRepository.findByReceiptHash(hash(code))
                .map(ballot -> new ReceiptResponse(ballotChain.isIntact(ballot) ? Status.COUNTED : Status.CHANGED,
                        ballot.getElection().getTitle()))
                .orElseGet(() -> new ReceiptResponse(Status.NOT_FOUND, null));
    }
}
