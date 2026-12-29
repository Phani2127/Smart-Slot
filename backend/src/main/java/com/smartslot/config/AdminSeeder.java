package com.smartslot.config;

import com.smartslot.user.entity.Role;
import com.smartslot.user.entity.User;
import com.smartslot.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/**
 * Seeds an initial ADMIN account exclusively from environment-driven properties
 * when {@code app.admin-seed.enabled=true} and the account does not yet exist.
 */
@Component
public class AdminSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminSeeder.class);

    private final AppProperties properties;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public AdminSeeder(AppProperties properties,
                       UserRepository userRepository,
                       PasswordEncoder passwordEncoder) {
        this.properties = properties;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        AppProperties.AdminSeed seed = properties.adminSeed();
        if (seed == null || !seed.enabled()) {
            return;
        }
        if (seed.email() == null || seed.email().isBlank()
                || seed.password() == null || seed.password().isBlank()) {
            log.warn("Admin seeding is enabled, but ADMIN_EMAIL or ADMIN_PASSWORD is empty. Skipping.");
            return;
        }

        String normalizedEmail = seed.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmail(normalizedEmail)) {
            return;
        }

        User admin = new User(
                normalizedEmail,
                passwordEncoder.encode(seed.password()),
                seed.fullName() == null || seed.fullName().isBlank() ? "Platform Admin" : seed.fullName().trim(),
                null,
                Role.ADMIN
        );
        userRepository.save(admin);
        log.info("Seeded initial ADMIN account for {}", normalizedEmail);
    }
}
