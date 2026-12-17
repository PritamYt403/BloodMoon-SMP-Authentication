package com.bloodmoon.police;

import org.bukkit.plugin.java.JavaPlugin;

import java.sql.SQLException;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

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

    private final JavaPlugin plugin;
    private final DatabaseManager database;
    private final SessionManager sessions;

    public AuthManager(
            JavaPlugin plugin,
            DatabaseManager database,
            SessionManager sessions
    ) {
        this.plugin = plugin;
        this.database = database;
        this.sessions = sessions;
    }

    public CompletableFuture<Result> registerAsync(
            UUID uuid,
            String username,
            String password
    ) {
        return CompletableFuture.supplyAsync(() -> {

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

                return Result.SUCCESS;

            } catch (SQLException exception) {
                plugin.getLogger().severe(
                        "Registration database error for "
                                + uuid + ": " + exception.getMessage()
                );

                return Result.DATABASE_ERROR;
            }

        });
    }

    public CompletableFuture<Result> loginAsync(
            UUID uuid,
            String password
    ) {
        return CompletableFuture.supplyAsync(() -> {

            if (sessions.isAuthenticated(uuid)) {
                return Result.ALREADY_AUTHENTICATED;
            }

            try {
                var storedHash = database.getPasswordHash(uuid);

                if (storedHash.isEmpty()) {
                    return Result.NOT_REGISTERED;
                }

                if (!PasswordManager.verifyPassword(
                        password,
                        storedHash.get()
                )) {
                    return Result.WRONG_PASSWORD;
                }

                return Result.SUCCESS;

            } catch (SQLException exception) {
                plugin.getLogger().severe(
                        "Login database error for "
                                + uuid + ": " + exception.getMessage()
                );

                return Result.DATABASE_ERROR;
            }

        });
    }

    public CompletableFuture<Result> changePasswordAsync(
            UUID uuid,
            String oldPassword,
            String newPassword
    ) {
        return CompletableFuture.supplyAsync(() -> {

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
                        oldPassword,
                        storedHash.get()
                )) {
                    return Result.WRONG_PASSWORD;
                }

                String newHash =
                        PasswordManager.hashPassword(newPassword);

                if (database.updatePassword(uuid, newHash)) {
                    return Result.SUCCESS;
                }

                return Result.DATABASE_ERROR;

            } catch (SQLException exception) {
                plugin.getLogger().severe(
                        "Password change database error for "
                                + uuid + ": " + exception.getMessage()
                );

                return Result.DATABASE_ERROR;
            }

        });
    }

    public void authenticate(UUID uuid) {
        sessions.authenticate(uuid);
    }

    public boolean isAuthenticated(UUID uuid) {
        return sessions.isAuthenticated(uuid);
    }

    public void logout(UUID uuid) {
        sessions.logout(uuid);
    }
}
