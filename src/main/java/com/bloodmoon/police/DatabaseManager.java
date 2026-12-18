
package com.bloodmoon.police;

import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.*;
import java.time.Instant;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;

public final class DatabaseManager implements AutoCloseable {

    private static final int DATABASE_VERSION = 2;

    private final JavaPlugin plugin;
    private final Path databasePath;
    private Connection connection;

    public DatabaseManager(JavaPlugin plugin)
            throws SQLException, IOException {

        this.plugin = plugin;

        Path folder = plugin.getDataFolder()
                .toPath()
                .resolve("database");

        Files.createDirectories(folder);

        databasePath = folder.resolve("auth.db");

        try {
            connect();
            initializeDatabase();

        } catch (SQLException | IOException | RuntimeException exception) {

            if (connection != null) {
                try {
                    if (!connection.isClosed()) {
                        connection.close();
                    }
                } catch (SQLException closeException) {
                    exception.addSuppressed(closeException);

                    plugin.getLogger().severe(
                            "Could not close database connection after "
                                    + "initialization failure: "
                                    + closeException.getMessage()
                    );
                }
            }

            throw exception;
        }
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

    private synchronized void initializeDatabase()
            throws SQLException, IOException {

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

        if (currentVersion > 0 && currentVersion < DATABASE_VERSION) {
            createPreMigrationBackup(currentVersion);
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

                statement.execute("""
                    CREATE INDEX IF NOT EXISTS idx_players_username
                    ON players(username)
                    """);

                statement.execute("""
                    CREATE TABLE IF NOT EXISTS auth_lockouts (
                        uuid TEXT PRIMARY KEY NOT NULL,
                        expires_at INTEGER NOT NULL,
                        created_at INTEGER NOT NULL
                    )
                    """);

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

        plugin.getLogger().info(
                "Authentication database initialized. Schema version: "
                        + DATABASE_VERSION
        );
    }

    private synchronized void createPreMigrationBackup(int oldVersion)
            throws SQLException, IOException {

        Path backupFolder = plugin.getDataFolder()
                .toPath()
                .resolve("database")
                .resolve("migrations");

        Files.createDirectories(backupFolder);

        String filename = "auth-before-v"
                + oldVersion
                + "-migration-"
                + Instant.now().toEpochMilli()
                + ".db";

        Path backupPath = backupFolder.resolve(filename);

        if (Files.exists(backupPath)) {
            throw new IOException(
                    "Migration backup already exists: " + backupPath
            );
        }

        String safePath = backupPath.toAbsolutePath()
                .toString()
                .replace("'", "''");

        try (Statement statement = connection.createStatement()) {
            statement.execute(
                    "VACUUM INTO '" + safePath + "'"
            );
        }

        try {
            verifyPreMigrationBackup(backupPath);

        } catch (SQLException | IOException exception) {

            try {
                Files.deleteIfExists(backupPath);
            } catch (IOException cleanupException) {
                exception.addSuppressed(cleanupException);
            }

            throw exception;
        }

        plugin.getLogger().info(
                "Verified pre-migration database backup created: "
                        + backupPath
        );
    }

    private void verifyPreMigrationBackup(Path backupPath)
            throws SQLException, IOException {

        if (!Files.exists(backupPath) || Files.size(backupPath) <= 0) {
            throw new IOException(
                    "Pre-migration backup is missing or empty."
            );
        }

        String url = "jdbc:sqlite:" + backupPath.toAbsolutePath();

        try (Connection backupConnection =
                     DriverManager.getConnection(url);
             Statement statement = backupConnection.createStatement()) {

            try (ResultSet result =
                         statement.executeQuery("PRAGMA integrity_check")) {

                if (!result.next()
                        || !"ok".equalsIgnoreCase(result.getString(1))) {

                    throw new SQLException(
                            "Pre-migration backup integrity check failed."
                    );
                }

                if (result.next()) {
                    throw new SQLException(
                            "Pre-migration backup integrity check "
                                    + "returned unexpected results."
                    );
                }
            }

            boolean playersTableExists;

            try (ResultSet result = statement.executeQuery("""
                    SELECT 1
                    FROM sqlite_master
                    WHERE type = 'table'
                    AND name = 'players'
                    LIMIT 1
                    """)) {

                playersTableExists = result.next();
            }

            if (!playersTableExists) {
                throw new SQLException(
                        "Pre-migration backup is missing the players table."
                );
            }

            try (ResultSet result =
                         statement.executeQuery("SELECT COUNT(*) FROM players")) {

                if (!result.next()) {
                    throw new SQLException(
                            "Could not verify players table in migration backup."
                    );
                }

                result.getLong(1);
            }
        }
    }

    private synchronized void checkDatabaseIntegrity()
            throws SQLException {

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

    public synchronized boolean accountExists(UUID uuid)
            throws SQLException {

        String sql = """
                SELECT 1 FROM players
                WHERE uuid = ?
                LIMIT 1
                """;

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(1, uuid.toString());

            try (ResultSet result = statement.executeQuery()) {
                return result.next();
            }
        }
    }

    public synchronized Optional<String> getPasswordHash(UUID uuid)
            throws SQLException {

        String sql = """
                SELECT password_hash
                FROM players
                WHERE uuid = ?
                """;

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(1, uuid.toString());

            try (ResultSet result = statement.executeQuery()) {

                if (result.next()) {
                    return Optional.of(
                            result.getString("password_hash")
                    );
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
                    uuid,
                    username,
                    password_hash,
                    created_at,
                    updated_at
                ) VALUES (?, ?, ?, ?, ?)
                """;

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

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

            try (PreparedStatement statement =
                         connection.prepareStatement(sql)) {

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

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(1, username);
            statement.setLong(2, System.currentTimeMillis());
            statement.setString(3, uuid.toString());

            statement.executeUpdate();
        }
    }

    public synchronized void saveLockout(
            UUID uuid,
            long expiresAt
    ) throws SQLException {

        String sql = """
                INSERT INTO auth_lockouts (
                    uuid,
                    expires_at,
                    created_at
                )
                VALUES (?, ?, ?)
                ON CONFLICT(uuid) DO UPDATE SET
                    expires_at = excluded.expires_at,
                    created_at = excluded.created_at
                """;

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(1, uuid.toString());
            statement.setLong(2, expiresAt);
            statement.setLong(3, System.currentTimeMillis());

            statement.executeUpdate();
        }
    }

    public synchronized OptionalLong getLockoutExpiry(UUID uuid)
            throws SQLException {

        String sql = """
                SELECT expires_at
                FROM auth_lockouts
                WHERE uuid = ?
                """;

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(1, uuid.toString());

            try (ResultSet result = statement.executeQuery()) {

                if (result.next()) {
                    return OptionalLong.of(
                            result.getLong("expires_at")
                    );
                }

                return OptionalLong.empty();
            }
        }
    }

    public synchronized void deleteLockout(UUID uuid)
            throws SQLException {

        String sql = """
                DELETE FROM auth_lockouts
                WHERE uuid = ?
                """;

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setString(1, uuid.toString());
            statement.executeUpdate();
        }
    }

    public synchronized int deleteExpiredLockouts(long now)
            throws SQLException {

        String sql = """
                DELETE FROM auth_lockouts
                WHERE expires_at <= ?
                """;

        try (PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setLong(1, now);
            return statement.executeUpdate();
        }
    }

    public synchronized void createBackup(Path destination)
            throws SQLException {

        if (connection == null || connection.isClosed()) {
            throw new SQLException(
                    "Database connection is closed."
            );
        }

        if (Files.exists(destination)) {
            throw new SQLException(
                    "Backup destination already exists."
            );
        }

        String safePath = destination.toAbsolutePath()
                .toString()
                .replace("'", "''");

        try (Statement statement = connection.createStatement()) {
            statement.execute(
                    "VACUUM INTO '" + safePath + "'"
            );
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

        SQLException closeFailure = null;

        // A failed or busy WAL checkpoint must never prevent the JDBC
        // connection from being closed during plugin shutdown.
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(
                     "PRAGMA wal_checkpoint(TRUNCATE)"
             )) {

            if (result.next() && result.getInt(1) != 0) {
                closeFailure = new SQLException(
                        "WAL checkpoint was busy; the connection will still be closed."
                );
            }

        } catch (SQLException checkpointException) {
            closeFailure = checkpointException;
        }

        try {
            connection.close();

        } catch (SQLException connectionException) {
            if (closeFailure == null) {
                closeFailure = connectionException;
            } else {
                closeFailure.addSuppressed(connectionException);
            }
        }

        if (closeFailure != null) {
            throw closeFailure;
        }

        plugin.getLogger().info(
                "Authentication database closed safely."
        );
    }
}
