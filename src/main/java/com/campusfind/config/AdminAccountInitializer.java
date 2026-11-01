package com.campusfind.config;

import com.campusfind.enums.Role;
import com.campusfind.repository.UserRepository;
import com.campusfind.service.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.Arrays;

/**
 * Initializes the primary administrative account on startup if none exists,
 * sourcing credentials securely from environment variables or application configuration.
 */
@Component
@Order(1)
public class AdminAccountInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminAccountInitializer.class);

    private final UserService userService;
    private final UserRepository userRepository;
    private final Environment environment;

    @Value("${app.security.admin.email:admin@campusfind.edu}")
    private String adminEmail;

    @Value("${app.security.admin.password:}")
    private String adminPassword;

    @Value("${app.security.admin.name:Campus Recovery Administrator}")
    private String adminName;

    @Value("${app.security.admin.student-id:ADMIN-001}")
    private String adminStaffId;

    public AdminAccountInitializer(UserService userService,
                                   UserRepository userRepository,
                                   Environment environment) {
        this.userService = userService;
        this.userRepository = userRepository;
        this.environment = environment;
    }

    @Override
    public void run(String... args) {
        // Provision Initial Administrator if no ADMIN account exists
        if (!userRepository.existsByRole(Role.ADMIN)) {
            if (adminPassword == null || adminPassword.isBlank()) {
                throw new IllegalStateException(
                        "Initial administrator provisioning requires the ADMIN_PASSWORD environment variable "
                        + "(or app.security.admin.password property) to be explicitly specified. "
                        + "No default administrator password is provided for security compliance."
                );
            }
            log.info("No administrator account detected. Provisioning initial admin from environment: {}", adminEmail);
            userService.createAdminUser(adminName, adminEmail, adminStaffId, adminPassword);
            log.info("Administrator account ready: {}", adminEmail);
        } else {
            log.info("Administrator account already exists in database. Existing administrator records preserved.");
        }

        // In dev profile, provision a demo student account for rapid local testing if none exists
        boolean isDev = Arrays.asList(environment.getActiveProfiles()).contains("dev");
        if (isDev && !userRepository.existsByRole(Role.STUDENT)) {
            log.info("Dev profile active: Provisioning initial demo student (student@college.edu)...");
            userService.createStudentUser(
                    "Priya Reddy",
                    "student@college.edu",
                    "324103210046",
                    "Student@CampusFind2026!"
            );
        }
    }
}
