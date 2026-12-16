package com.bloodmoon.police;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class LoginAttemptManager {

    private final BloodMoonPolice plugin;
    private final Map<UUID, Integer> attempts = new ConcurrentHashMap<>();

    public LoginAttemptManager(BloodMoonPolice plugin) {
        this.plugin = plugin;
    }

    public void recordFailure(Player player) {
        UUID uuid = player.getUniqueId();

        int current = attempts.merge(uuid, 1, Integer::sum);
        int maximum = Math.max(
                1,
                plugin.getConfig().getInt("auth.max-login-attempts", 3)
        );

        if (current >= maximum) {
            attempts.remove(uuid);

            player.kickPlayer(
                    ChatColor.RED + "Too many incorrect password attempts!\n"
                            + ChatColor.GRAY
                            + "Please rejoin and try again."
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

    public void reset(UUID uuid) {
        attempts.remove(uuid);
    }
}
