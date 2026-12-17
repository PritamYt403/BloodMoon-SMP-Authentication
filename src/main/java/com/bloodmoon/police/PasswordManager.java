
package com.bloodmoon.police;

import org.mindrot.jbcrypt.BCrypt;

import java.nio.charset.StandardCharsets;

public final class PasswordManager {

    private static final int BCRYPT_COST = 12;
    private static final int MIN_PASSWORD_LENGTH = 8;
    private static final int MAX_BCRYPT_BYTES = 72;

    private PasswordManager() {
    }

    public static boolean isValidPassword(String password) {

        if (password == null) {
            return false;
        }

        int length = password.length();

        int byteLength = password.getBytes(
                StandardCharsets.UTF_8
        ).length;

        return length >= MIN_PASSWORD_LENGTH
                && byteLength <= MAX_BCRYPT_BYTES;
    }

    public static String hashPassword(String password) {

        if (!isValidPassword(password)) {
            throw new IllegalArgumentException(
                    "Password must be at least 8 characters and within BCrypt's byte limit."
            );
        }

        return BCrypt.hashpw(
                password,
                BCrypt.gensalt(BCRYPT_COST)
        );
    }

    public static boolean verifyPassword(
            String password,
            String storedHash
    ) {

        // Apply the same validation rules used during registration.
        if (!isValidPassword(password)) {
            return false;
        }

        if (storedHash == null || storedHash.isBlank()) {
            return false;
        }

        try {
            return BCrypt.checkpw(password, storedHash);

        } catch (IllegalArgumentException exception) {
            return false;
        }
    }
}
