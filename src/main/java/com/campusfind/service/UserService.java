package com.campusfind.service;

import com.campusfind.dto.UserRegistrationDto;
import com.campusfind.entity.User;
import com.campusfind.enums.Role;

import java.util.Optional;

/**
 * Service managing user registration, credential validation, and role assignment.
 */
public interface UserService {

    /**
     * Registers a new student account with validated details and encoded password.
     * Enforces Role.STUDENT assignment.
     */
    User registerStudent(UserRegistrationDto registrationDto);

    /**
     * Finds a user by email address (case-insensitive).
     */
    Optional<User> findByEmail(String email);

    /**
     * Checks if an email is already registered.
     */
    boolean existsByEmail(String email);

    /**
     * Provisions an administrator account. Used by system startup initializers.
     */
    User createAdminUser(String fullName, String email, String staffId, String rawPassword);

    /**
     * Provisions a student account. Used by dev seeders or testing.
     */
    User createStudentUser(String fullName, String email, String studentId, String rawPassword);

    /**
     * Total registered users count.
     */
    long countUsers();

    /**
     * Count users by role.
     */
    long countByRole(Role role);
}
