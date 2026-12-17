package com.bloodmoon.police;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class LoginAttemptManager {

    private final BloodMoonPolice plugin;

    private final Map<UUID, Integer> attempts = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lockouts = new ConcurrentHashMap<>();

    public LoginAttemptManager(BloodMoonPolice plugin) {
        this.plugin = plugin;
    }

    public int getMaximumAttempts() {
        return Math.max(1,
                plugin.getConfig().getInt("auth.max-login-attempts", 3));
    }

    public int getLockoutSeconds() {
        return Math.max(1,
                plugin.getConfig().getInt("auth.lockout-seconds", 120));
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

            lockouts.put(uuid, expiry);

            player.kickPlayer(
                    ChatColor.RED + "Too many incorrect attempts!\n"
                            + ChatColor.YELLOW
                            + "Login and registration are locked for "
                            + getLockoutSeconds() + " seconds."
            );
            return;
        }

        player.sendMessage(
                ChatColor.RED + "Incorrect password! "
                        + ChatColor.YELLOW + (maximum - current)
                        + ChatColor.GRAY + " attempts remaining."
        );
    }

    public boolean isLockedOut(UUID uuid) {
        Long expiry = lockouts.get(uuid);

        if (expiry == null) {
            return false;
        }

        if (System.currentTimeMillis() >= expiry) {
            lockouts.remove(uuid, expiry);
            attempts.remove(uuid);
            return false;
        }

        return true;
    }

    public void notifyLockedOut(Player player) {
        if (player == null || !player.isOnline()) {
            return;
        }

        long remainingMillis = lockouts.getOrDefault(
                player.getUniqueId(), 0L
        ) - System.currentTimeMillis();

        long remainingSeconds = Math.max(
                1,
                (remainingMillis + 999) / 1000
        );

        player.sendMessage(
                ChatColor.RED + "Authentication is temporarily locked!"
        );

        player.sendMessage(
                ChatColor.YELLOW + "Try again in "
                        + remainingSeconds + " seconds."
        );
    }

    public void reset(UUID uuid) {
        attempts.remove(uuid);
        lockouts.remove(uuid);
    }

    public void clearAll() {
        attempts.clear();
        lockouts.clear();
    }
}
