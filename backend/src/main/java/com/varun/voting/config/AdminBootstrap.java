package com.varun.voting.config;

import com.varun.voting.model.Role;
import com.varun.voting.model.Voter;
import com.varun.voting.repository.VoterRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Creates the first admin from ADMIN_VOTER_ID and ADMIN_PASSWORD. An existing account is left untouched. */
@Slf4j
@Component
@RequiredArgsConstructor
public class AdminBootstrap implements ApplicationRunner {

    private final VoterRepository voterRepository;
    private final PasswordEncoder passwordEncoder;
    private final AppProperties properties;

    @Override
    public void run(ApplicationArguments args) {
        AppProperties.Admin admin = properties.admin();
        if (voterRepository.existsByVoterId(admin.voterId())) {
            return;
        }
        voterRepository.save(new Voter("System Admin", admin.voterId(),
                passwordEncoder.encode(admin.password()), Role.ADMIN, null));
        log.info("Created the initial admin account");
    }
}
