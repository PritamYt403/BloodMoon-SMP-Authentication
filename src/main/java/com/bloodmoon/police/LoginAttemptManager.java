package com.bloodmoon.police;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import java.sql.SQLException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class LoginAttemptManager {

    private final BloodMoonPolice plugin;
    private final DatabaseManager database;

    private final Map<UUID, Integer> attempts =
            new ConcurrentHashMap<>();

    private final Map<UUID, Long> lockouts =
            new ConcurrentHashMap<>();

    public LoginAttemptManager(
            BloodMoonPolice plugin,
            DatabaseManager database
    ) {
        this.plugin = plugin;
        this.database = database;
    }

    public int getMaximumAttempts() {
        return Math.max(
                1,
                plugin.getConfig().getInt(
                        "auth.max-login-attempts",
                        3
                )
        );
    }

    public int getLockoutSeconds() {
        return Math.max(
                1,
                plugin.getConfig().getInt(
                        "auth.lockout-seconds",
                        120
                )
        );
    }

    public void recordFailure(Player player) {

        if (player == null || !player.isOnline()) {
            return;
        }

        UUID uuid = player.getUniqueId();

        if (isLockedOut(uuid)) {
            notifyLockedOut(player);
            return;
        }

        int maximum = getMaximumAttempts();

        int current = attempts.compute(
                uuid,
                (key, previous) -> Math.min(
                        maximum,
                        (previous == null ? 0 : previous) + 1
                )
        );

        if (current >= maximum) {

            long expiry = System.currentTimeMillis()
                    + (getLockoutSeconds() * 1000L);

            try {
                // Persist expiry before kicking the player.
                database.saveLockout(uuid, expiry);
                lockouts.put(uuid, expiry);

            } catch (SQLException exception) {

                // Fail closed if persistence fails.
                lockouts.put(uuid, Long.MAX_VALUE);

                plugin.getLogger().severe(
                        "Could not save authentication lockout for "
                                + uuid + ": "
                                + exception.getMessage()
                );

                player.kickPlayer(
                        ChatColor.RED
                                + "Authentication temporarily unavailable.\n"
                                + ChatColor.YELLOW
                                + "Please contact an administrator."
                );

                return;
            }

            player.kickPlayer(
                    ChatColor.RED
                            + "Too many incorrect attempts!\n"
                            + ChatColor.YELLOW
                            + "Login and registration are locked for "
                            + getLockoutSeconds()
                            + " seconds."
            );

            return;
        }

        player.sendMessage(
                ChatColor.RED + "Incorrect password! "
                        + ChatColor.YELLOW
                        + (maximum - current)
                        + ChatColor.GRAY
                        + " attempts remaining."
        );
    }

    public boolean isLockedOut(UUID uuid) {

        Long cachedExpiry = lockouts.get(uuid);

        if (cachedExpiry != null) {
            return checkExpiry(uuid, cachedExpiry);
        }

        try {
            var savedExpiry = database.getLockoutExpiry(uuid);

            if (savedExpiry.isEmpty()) {
                return false;
            }

            long expiry = savedExpiry.getAsLong();
            lockouts.put(uuid, expiry);

            return checkExpiry(uuid, expiry);

        } catch (SQLException exception) {

            // Fail closed if database lookup fails.
            lockouts.put(uuid, Long.MAX_VALUE);

            plugin.getLogger().severe(
                    "Could not read authentication lockout for "
                            + uuid + ": "
                            + exception.getMessage()
            );

            return true;
        }
    }

    private boolean checkExpiry(UUID uuid, long expiry) {

        if (expiry == Long.MAX_VALUE) {
            return true;
        }

        if (System.currentTimeMillis() < expiry) {
            return true;
        }

        lockouts.remove(uuid, expiry);
        attempts.remove(uuid);

        try {
            database.deleteLockout(uuid);

        } catch (SQLException exception) {

            // Expired lockout is no longer active, but report cleanup failure.
            plugin.getLogger().warning(
                    "Could not delete expired lockout for "
                            + uuid + ": "
                            + exception.getMessage()
            );
        }

        return false;
    }

    public void notifyLockedOut(Player player) {

        if (player == null || !player.isOnline()) {
            return;
        }

        UUID uuid = player.getUniqueId();

        if (!isLockedOut(uuid)) {
            return;
        }

        long expiry = lockouts.getOrDefault(
                uuid,
                Long.MAX_VALUE
        );

        if (expiry == Long.MAX_VALUE) {
            player.sendMessage(
                    ChatColor.RED
                            + "Authentication is temporarily unavailable."
            );
            player.sendMessage(
                    ChatColor.YELLOW
                            + "Please contact an administrator."
            );
            return;
        }

        long remainingMillis =
                expiry - System.currentTimeMillis();

        long remainingSeconds = Math.max(
                1,
                (remainingMillis + 999) / 1000
        );

        player.sendMessage(
                ChatColor.RED
                        + "Authentication is temporarily locked!"
        );

        player.sendMessage(
                ChatColor.YELLOW
                        + "Try again in "
                        + remainingSeconds
                        + " seconds."
        );
    }

    public void reset(UUID uuid) {

        attempts.remove(uuid);
        lockouts.remove(uuid);

        try {
            database.deleteLockout(uuid);

        } catch (SQLException exception) {

            // Restore fail-closed state if the database cannot clear it.
            lockouts.put(uuid, Long.MAX_VALUE);

            plugin.getLogger().severe(
                    "Could not clear authentication lockout for "
                            + uuid + ": "
                            + exception.getMessage()
            );
        }
    }

    public void clearAll() {
        // Do not delete database lockouts on shutdown.
        attempts.clear();
        lockouts.clear();
    }
}
