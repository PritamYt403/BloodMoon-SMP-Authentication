
package com.bloodmoon.police;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class LoginAttemptManager {

    private final BloodMoonPolice plugin;

    private final Map<UUID, Integer> attempts =
            new ConcurrentHashMap<>();

    public LoginAttemptManager(BloodMoonPolice plugin) {
        this.plugin = plugin;
    }

    public void recordFailure(Player player) {

        if (player == null || !player.isOnline()) {
            return;
        }

        UUID uuid = player.getUniqueId();

        int maximum = Math.max(
                1,
                plugin.getConfig().getInt(
                        "auth.max-login-attempts",
                        3
                )
        );

        int current = attempts.compute(
                uuid,
                (key, previous) -> Math.min(
                        maximum,
                        (previous == null ? 0 : previous) + 1
                )
        );

        if (current >= maximum) {

            player.kickPlayer(
                    ChatColor.RED
                            + "Too many incorrect password attempts!\n"
                            + ChatColor.GRAY
                            + "Your login attempts are temporarily blocked.\n"
                            + ChatColor.YELLOW
                            + "You may try again after restarting the server."
            );

            return;
        }

        int remaining = maximum - current;

        player.sendMessage(
                ChatColor.RED + "Incorrect password! "
                        + ChatColor.YELLOW + remaining
                        + ChatColor.GRAY + " attempts remaining."
        );
    }

    public int getAttempts(UUID uuid) {
        return attempts.getOrDefault(uuid, 0);
    }

    public void reset(UUID uuid) {
        attempts.remove(uuid);
    }

    public void clearAll() {
        attempts.clear();
    }
}
