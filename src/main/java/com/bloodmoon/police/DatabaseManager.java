
package com.bloodmoon.police;

import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.*;
import java.util.Optional;
import java.util.UUID;

public final class DatabaseManager implements AutoCloseable {

    private static final int DATABASE_VERSION = 1;

    private final JavaPlugin plugin;
    private final Path databasePath;
    private Connection connection;

    public DatabaseManager(JavaPlugin plugin) throws SQLException, IOException {
        this.plugin = plugin;

        Path folder = plugin.getDataFolder().toPath().resolve("database");
        Files.createDirectories(folder);

        databasePath = folder.resolve("auth.db");

        connect();
        initializeDatabase();
    }

    private synchronized void connect() throws SQLException {
        connection = DriverManager.getConnection(
                "jdbc:sqlite:" + databasePath.toAbsolutePath()
        );

        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA journal_mode=WAL");
            statement.execute("PRAGMA synchronous=FULL");
            statement.execute("PRAGMA foreign_keys=ON");
            statement.execute("PRAGMA busy_timeout=10000");
        }
    }

    private synchronized void initializeDatabase() throws SQLException {
        checkDatabaseIntegrity();

        int currentVersion;

        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("PRAGMA user_version")) {
            currentVersion = result.next() ? result.getInt(1) : 0;
        }

        if (currentVersion > DATABASE_VERSION) {
            throw new SQLException(
                    "Database version is newer than this plugin supports."
            );
        }

        boolean oldAutoCommit = connection.getAutoCommit();

        try {
            connection.setAutoCommit(false);

            try (Statement statement = connection.createStatement()) {
                statement.execute("""
                    CREATE TABLE IF NOT EXISTS players (
                        uuid TEXT PRIMARY KEY NOT NULL,
                        username TEXT NOT NULL,
                        password_hash TEXT NOT NULL,
                        created_at INTEGER NOT NULL,
                        updated_at INTEGER NOT NULL
                    )
                    """);

                statement.execute(
                        "CREATE INDEX IF NOT EXISTS idx_players_username "
                                + "ON players(username)"
                );

                statement.execute(
                        "PRAGMA user_version = " + DATABASE_VERSION
                );
            }

            connection.commit();

        } catch (SQLException exception) {
            connection.rollback();
            throw exception;

        } finally {
            connection.setAutoCommit(oldAutoCommit);
        }

        plugin.getLogger().info("Authentication database initialized.");
    }

    private synchronized void checkDatabaseIntegrity() throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("PRAGMA integrity_check")) {

            if (!result.next()
                    || !"ok".equalsIgnoreCase(result.getString(1))) {
                throw new SQLException(
                        "Database integrity check failed."
                );
            }
        }
    }

    public synchronized boolean accountExists(UUID uuid) throws SQLException {
        String sql = "SELECT 1 FROM players WHERE uuid = ? LIMIT 1";

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, uuid.toString());

            try (ResultSet result = statement.executeQuery()) {
                return result.next();
            }
        }
    }

    public synchronized Optional<String> getPasswordHash(UUID uuid)
            throws SQLException {

        String sql = "SELECT password_hash FROM players WHERE uuid = ?";

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, uuid.toString());

            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) {
                    return Optional.of(result.getString("password_hash"));
                }

                return Optional.empty();
            }
        }
    }

    public synchronized void createAccount(
            UUID uuid,
            String username,
            String passwordHash
    ) throws SQLException {

        long now = System.currentTimeMillis();

        String sql = """
            INSERT INTO players (
                uuid, username, password_hash, created_at, updated_at
            ) VALUES (?, ?, ?, ?, ?)
            """;

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, uuid.toString());
            statement.setString(2, username);
            statement.setString(3, passwordHash);
            statement.setLong(4, now);
            statement.setLong(5, now);

            statement.executeUpdate();
        }
    }

    public synchronized boolean updatePassword(
            UUID uuid,
            String newPasswordHash
    ) throws SQLException {

        boolean oldAutoCommit = connection.getAutoCommit();

        try {
            connection.setAutoCommit(false);

            String sql = """
                UPDATE players
                SET password_hash = ?, updated_at = ?
                WHERE uuid = ?
                """;

            int updated;

            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, newPasswordHash);
                statement.setLong(2, System.currentTimeMillis());
                statement.setString(3, uuid.toString());

                updated = statement.executeUpdate();
            }

            connection.commit();
            return updated == 1;

        } catch (SQLException exception) {
            connection.rollback();
            throw exception;

        } finally {
            connection.setAutoCommit(oldAutoCommit);
        }
    }

    public synchronized void updateUsername(
            UUID uuid,
            String username
    ) throws SQLException {

        String sql = """
            UPDATE players
            SET username = ?, updated_at = ?
            WHERE uuid = ?
            """;

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, username);
            statement.setLong(2, System.currentTimeMillis());
            statement.setString(3, uuid.toString());

            statement.executeUpdate();
        }
    }

    public synchronized void createBackup(Path destination)
            throws SQLException {

        if (connection == null || connection.isClosed()) {
            throw new SQLException("Database connection is closed.");
        }

        if (Files.exists(destination)) {
            throw new SQLException("Backup destination already exists.");
        }

        String safePath = destination.toAbsolutePath()
                .toString()
                .replace("'", "''");

        try (Statement statement = connection.createStatement()) {
            statement.execute("VACUUM INTO '" + safePath + "'");
        }
    }

    public Path getDatabasePath() {
        return databasePath;
    }

    @Override
    public synchronized void close() throws SQLException {
        if (connection == null || connection.isClosed()) {
            return;
        }

        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA wal_checkpoint(TRUNCATE)");
        }

        connection.close();

        plugin.getLogger().info("Authentication database closed safely.");
    }
}
