package com.paylink.accounts;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.accounts.application.PasswordHasher;
import org.junit.jupiter.api.Test;

class PasswordHasherTest {

    @Test
    void correctPasswordMatches() {
        String stored = PasswordHasher.hash("S3cret-pass");
        assertTrue(PasswordHasher.matches("S3cret-pass", stored));
    }

    @Test
    void wrongPasswordDoesNotMatch() {
        String stored = PasswordHasher.hash("S3cret-pass");
        assertFalse(PasswordHasher.matches("other-pass", stored));
    }

    @Test
    void sameValueGivesDifferentHashesAndTheHashFitsTheColumn() {
        String first = PasswordHasher.hash("S3cret-pass");
        String second = PasswordHasher.hash("S3cret-pass");
        assertNotEquals(first, second);
        assertTrue(first.length() <= 100);
        assertFalse(first.contains("S3cret-pass"));
    }

    @Test
    void brokenStoredTextDoesNotMatch() {
        assertFalse(PasswordHasher.matches("x", "plain-text"));
    }
}
