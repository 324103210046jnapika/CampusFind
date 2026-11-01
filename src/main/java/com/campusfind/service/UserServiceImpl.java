package com.campusfind.service;

import com.campusfind.dto.UserRegistrationDto;
import com.campusfind.entity.User;
import com.campusfind.enums.Role;
import com.campusfind.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;
import java.util.Optional;

/**
 * Production implementation of UserService managing password hashing, user registration,
 * and role-based provisioning.
 */
@Service
@Transactional(readOnly = true)
public class UserServiceImpl implements UserService {

    private static final Logger log = LoggerFactory.getLogger(UserServiceImpl.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserServiceImpl(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public User registerStudent(UserRegistrationDto dto) {
        Objects.requireNonNull(dto, "Registration details cannot be null");

        String normalizedEmail = dto.getEmail().trim().toLowerCase();

        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new IllegalArgumentException("An account with this email address already exists.");
        }

        if (!dto.isPasswordConfirmed()) {
            throw new IllegalArgumentException("Passwords do not match.");
        }

        // Public registration is ALWAYS assigned Role.STUDENT
        User user = new User(
                dto.getFullName().trim(),
                normalizedEmail,
                dto.getStudentId() != null ? dto.getStudentId().trim() : null,
                passwordEncoder.encode(dto.getPassword()),
                Role.STUDENT
        );

        User savedUser = userRepository.save(user);
        log.info("Successfully registered student account: {} ({})", savedUser.getEmail(), savedUser.getStudentId());
        return savedUser;
    }

    @Override
    public Optional<User> findByEmail(String email) {
        if (email == null || email.isBlank()) {
            return Optional.empty();
        }
        return userRepository.findByEmailIgnoreCase(email.trim());
    }

    @Override
    public boolean existsByEmail(String email) {
        if (email == null || email.isBlank()) {
            return false;
        }
        return userRepository.existsByEmailIgnoreCase(email.trim());
    }

    @Override
    @Transactional
    public User createAdminUser(String fullName, String email, String staffId, String rawPassword) {
        String normalizedEmail = email.trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            log.info("Admin user already exists with email: {}", normalizedEmail);
            return userRepository.findByEmailIgnoreCase(normalizedEmail).orElseThrow();
        }

        User admin = new User(
                fullName.trim(),
                normalizedEmail,
                staffId != null ? staffId.trim() : "ADMIN-001",
                passwordEncoder.encode(rawPassword),
                Role.ADMIN
        );

        User savedAdmin = userRepository.save(admin);
        log.info("Provisioned initial administrator account: {}", savedAdmin.getEmail());
        return savedAdmin;
    }

    @Override
    @Transactional
    public User createStudentUser(String fullName, String email, String studentId, String rawPassword) {
        String normalizedEmail = email.trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            return userRepository.findByEmailIgnoreCase(normalizedEmail).orElseThrow();
        }

        User student = new User(
                fullName.trim(),
                normalizedEmail,
                studentId != null ? studentId.trim() : null,
                passwordEncoder.encode(rawPassword),
                Role.STUDENT
        );

        return userRepository.save(student);
    }

    @Override
    public long countUsers() {
        return userRepository.count();
    }

    @Override
    public long countByRole(Role role) {
        return userRepository.countByRole(role);
    }
}
