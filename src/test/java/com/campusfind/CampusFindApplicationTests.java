package com.campusfind;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

/**
 * Context load test verifying that Spring ApplicationContext
 * initializes cleanly with the isolated 'test' profile.
 */
@SpringBootTest
@ActiveProfiles("test")
class CampusFindApplicationTests {

    @Test
    @DisplayName("Application Context boots cleanly with isolated test profile")
    void contextLoads() {
        assertDoesNotThrow(() -> {
            // Context successfully loaded without exceptions
        });
    }
}
