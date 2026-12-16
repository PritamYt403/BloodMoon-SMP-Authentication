
package com.bloodmoon.police;

import java.sql.SQLException;
import java.util.UUID;

public final class AuthManager {

    public enum Result {
        SUCCESS,
        ALREADY_AUTHENTICATED,
        ALREADY_REGISTERED,
        NOT_REGISTERED,
        WRONG_PASSWORD,
        INVALID_PASSWORD,
        SAME_PASSWORD,
        NOT_AUTHENTICATED,
        DATABASE_ERROR
    }

    private final DatabaseManager database;
    private final SessionManager sessions;

    public AuthManager(
            DatabaseManager database,
            SessionManager sessions
    ) {
        this.database = database;
        this.sessions = sessions;
    }

    public Result register(UUID uuid, String username, String password) {

        if (sessions.isAuthenticated(uuid)) {
            return Result.ALREADY_AUTHENTICATED;
        }

        if (!PasswordManager.isValidPassword(password)) {
            return Result.INVALID_PASSWORD;
        }

        try {
            if (database.accountExists(uuid)) {
                return Result.ALREADY_REGISTERED;
            }

            String hash = PasswordManager.hashPassword(password);

            database.createAccount(uuid, username, hash);

            sessions.authenticate(uuid);

            return Result.SUCCESS;

        } catch (SQLException exception) {
            exception.printStackTrace();
            return Result.DATABASE_ERROR;
        }
    }

    public Result login(UUID uuid, String password) {

        if (sessions.isAuthenticated(uuid)) {
            return Result.ALREADY_AUTHENTICATED;
        }

        try {
            var storedHash = database.getPasswordHash(uuid);

            if (storedHash.isEmpty()) {
                return Result.NOT_REGISTERED;
            }

            if (!PasswordManager.verifyPassword(
                    password, storedHash.get())) {
                return Result.WRONG_PASSWORD;
            }

            sessions.authenticate(uuid);

            return Result.SUCCESS;

        } catch (SQLException exception) {
            exception.printStackTrace();
            return Result.DATABASE_ERROR;
        }
    }

    public Result changePassword(
            UUID uuid,
            String oldPassword,
            String newPassword
    ) {

        if (!sessions.isAuthenticated(uuid)) {
            return Result.NOT_AUTHENTICATED;
        }

        if (!PasswordManager.isValidPassword(newPassword)) {
            return Result.INVALID_PASSWORD;
        }

        if (oldPassword.equals(newPassword)) {
            return Result.SAME_PASSWORD;
        }

        try {
            var storedHash = database.getPasswordHash(uuid);

            if (storedHash.isEmpty()) {
                return Result.NOT_REGISTERED;
            }

            if (!PasswordManager.verifyPassword(
                    oldPassword, storedHash.get())) {
                return Result.WRONG_PASSWORD;
            }

            String newHash = PasswordManager.hashPassword(newPassword);

            if (database.updatePassword(uuid, newHash)) {
                return Result.SUCCESS;
            }

            return Result.DATABASE_ERROR;

        } catch (SQLException exception) {
            exception.printStackTrace();
            return Result.DATABASE_ERROR;
        }
    }

    public boolean isAuthenticated(UUID uuid) {
        return sessions.isAuthenticated(uuid);
    }

    public void logout(UUID uuid) {
        sessions.logout(uuid);
    }
}
