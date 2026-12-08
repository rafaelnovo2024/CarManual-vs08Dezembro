package com.carmanual.carmanual.seed;

import com.carmanual.carmanual.models.User;
import com.carmanual.carmanual.repositories.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class AdminAccountSeeder implements CommandLineRunner {

    public static final String ADMIN_USERNAME = "admin@carmanual.com";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String adminPassword;

    public AdminAccountSeeder(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            @Value("${ADMIN_PASSWORD:}") String adminPassword) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminPassword = adminPassword;
    }

    @Override
    public void run(String... args) {
        userRepository.findByUsername(ADMIN_USERNAME).ifPresentOrElse(user -> {
            if (!"ADMIN".equalsIgnoreCase(user.getRole()) && !"ROLE_ADMIN".equalsIgnoreCase(user.getRole())) {
                throw new IllegalStateException(
                        "A conta administrativa já existe, mas não possui o perfil ADMIN.");
            }
        }, () -> {
            if (adminPassword == null || adminPassword.isBlank()) {
                throw new IllegalStateException(
                        "Defina a variável de ambiente ADMIN_PASSWORD para criar a conta administrativa.");
            }
            User admin = new User();
            admin.setUsername(ADMIN_USERNAME);
            admin.setPassword(passwordEncoder.encode(adminPassword));
            admin.setRole("ADMIN");
            userRepository.save(admin);
        });
    }
}
