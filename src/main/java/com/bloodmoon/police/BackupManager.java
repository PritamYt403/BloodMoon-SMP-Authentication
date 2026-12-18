
package com.bloodmoon.police;

import org.bukkit.Bukkit;
import org.bukkit.scheduler.BukkitTask;

import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

public final class BackupManager {

    private static final DateTimeFormatter FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss-SSS")
                    .withZone(ZoneOffset.UTC);

    private static final long MIN_INTERVAL_HOURS = 1;
    private static final long MAX_INTERVAL_HOURS = 8760;

    private final BloodMoonPolice plugin;
    private final DatabaseManager database;

    private BukkitTask backupTask;

    public BackupManager(
            BloodMoonPolice plugin,
            DatabaseManager database
    ) {
        this.plugin = plugin;
        this.database = database;
    }

    public synchronized void start() {

        if (backupTask != null) {
            return;
        }

        if (!plugin.getConfig().getBoolean("backup.enabled", true)) {
            plugin.getLogger().info(
                    "Automatic backups are disabled."
            );
            return;
        }

        long configuredHours = plugin.getConfig().getLong(
                "backup.interval-hours",
                1
        );

        long intervalHours = Math.max(
                MIN_INTERVAL_HOURS,
                Math.min(MAX_INTERVAL_HOURS, configuredHours)
        );

        if (configuredHours != intervalHours) {
            plugin.getLogger().warning(
                    "Invalid backup.interval-hours value: "
                            + configuredHours
                            + ". Clamped to "
                            + intervalHours
                            + " hour(s)."
            );
        }

        long intervalTicks = Math.multiplyExact(
                intervalHours,
                60L * 60L * 20L
        );

        backupTask = Bukkit.getScheduler().runTaskTimerAsynchronously(
                plugin,
                () -> {
                    try {
                        createBackup();

                    } catch (Exception exception) {

                        plugin.getLogger().severe(
                                "Automatic database backup failed: "
                                        + exception.getMessage()
                        );

                        exception.printStackTrace();
                    }
                },
                20L,
                intervalTicks
        );

        plugin.getLogger().info(
                "Automatic database backup enabled. Interval: "
                        + intervalHours + " hour(s)."
        );
    }

    public synchronized Path createBackup() throws Exception {

        Path backupFolder = plugin.getDataFolder()
                .toPath()
                .resolve("backups");

        Files.createDirectories(backupFolder);

        String timestamp = FORMATTER.format(Instant.now());

        String uniqueId = UUID.randomUUID()
                .toString()
                .substring(0, 8);

        String filename = "auth-" + timestamp + "-" + uniqueId;

        Path temporary = backupFolder.resolve(
                filename + ".tmp.db"
        );

        Path destination = backupFolder.resolve(
                filename + ".db"
        );

        try {

            if (Files.exists(temporary)
                    || Files.exists(destination)) {

                throw new IllegalStateException(
                        "Backup filename collision detected."
                );
            }

            database.createBackup(temporary);

            verifyBackup(temporary);

            try {

                Files.move(
                        temporary,
                        destination,
                        StandardCopyOption.ATOMIC_MOVE
                );

            } catch (AtomicMoveNotSupportedException exception) {

                plugin.getLogger().warning(
                        "Atomic move is not supported. "
                                + "Using a normal move for the verified backup."
                );

                Files.move(
                        temporary,
                        destination
                );
            }

            plugin.getLogger().info(
                    "Verified database backup created: "
                            + destination.getFileName()
            );

            try {

                retainBackups(backupFolder);

            } catch (Exception exception) {

                plugin.getLogger().severe(
                        "Backup was created, but old backup cleanup failed: "
                                + exception.getMessage()
                );

                exception.printStackTrace();
            }

            return destination;

        } catch (Exception exception) {

            Files.deleteIfExists(temporary);

            throw exception;
        }
    }

    private void verifyBackup(Path backup) throws SQLException {

        String url = "jdbc:sqlite:" + backup.toAbsolutePath();

        try (Connection testConnection =
                     DriverManager.getConnection(url);
             Statement statement = testConnection.createStatement()) {

            try (ResultSet result =
                         statement.executeQuery("PRAGMA integrity_check")) {

                if (!result.next()
                        || !"ok".equalsIgnoreCase(result.getString(1))) {

                    throw new SQLException(
                            "Backup integrity verification failed."
                    );
                }

                if (result.next()) {
                    throw new SQLException(
                            "Backup integrity check returned unexpected results."
                    );
                }
            }

            try (ResultSet result =
                         statement.executeQuery(
                                 "SELECT COUNT(*) FROM players"
                         )) {

                if (!result.next()) {
                    throw new SQLException(
                            "Backup player table verification failed."
                    );
                }

                result.getLong(1);
            }
        }
    }

    private void retainBackups(Path folder) throws Exception {

        int maximum = Math.max(
                1,
                plugin.getConfig().getInt(
                        "backup.max-backups",
                        20
                )
        );

        List<Path> backups;

        try (Stream<Path> stream = Files.list(folder)) {

            backups = stream
                    .filter(path -> path.getFileName()
                            .toString()
                            .matches(
                                    "auth-\\d{4}-\\d{2}-\\d{2}_"
                                            + "\\d{2}-\\d{2}-\\d{2}-"
                                            + "\\d{3}-[a-f0-9]{8}\\.db"
                            ))
                    .sorted(
                            Comparator.<Path, String>comparing(
                                    path -> path.getFileName().toString()
                            ).reversed()
                    )
                    .toList();
        }

        for (int i = maximum; i < backups.size(); i++) {
            Files.deleteIfExists(backups.get(i));
        }
    }

    public synchronized void stop() {

        if (backupTask != null) {
            backupTask.cancel();
            backupTask = null;
        }
    }
}
