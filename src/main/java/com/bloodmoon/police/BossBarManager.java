
package com.bloodmoon.police;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Sound;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class BossBarManager {

    private final BloodMoonPolice plugin;
    private final AuthManager authManager;

    private final Map<UUID, BossBar> bars = new ConcurrentHashMap<>();
    private final Map<UUID, BukkitTask> tasks = new ConcurrentHashMap<>();

    public BossBarManager(
            BloodMoonPolice plugin,
            AuthManager authManager
    ) {
        this.plugin = plugin;
        this.authManager = authManager;
    }

    public void start(Player player, boolean registered) {
        stop(player);

        int timeoutSeconds = Math.max(
                1,
                plugin.getConfig().getInt("auth.timeout-seconds", 60)
        );

        BossBar bar = Bukkit.createBossBar(
                (registered
                        ? ChatColor.RED + "Please login | "
                        : ChatColor.GREEN + "Please register | ")
                        + timeoutSeconds + "s",
                BarColor.PURPLE,
                BarStyle.SOLID
        );

        bar.addPlayer(player);
        bar.setVisible(true);

        bars.put(player.getUniqueId(), bar);

        final int[] remaining = {timeoutSeconds};

        BukkitTask task = Bukkit.getScheduler().runTaskTimer(
                plugin,
                () -> {
                    if (!player.isOnline()
                            || authManager.isAuthenticated(player.getUniqueId())) {
                        stop(player);
                        return;
                    }

                    int seconds = remaining[0];

                    bar.setTitle(
                            (registered
                                    ? ChatColor.RED + "Login required"
                                    : ChatColor.GREEN + "Registration required")
                                    + ChatColor.GRAY + " | "
                                    + ChatColor.YELLOW + seconds + "s"
                    );

                    bar.setProgress(
                            Math.max(0.0, seconds / (double) timeoutSeconds)
                    );

                    if (seconds == 10) {
                        play(
                                player,
                                Sound.BLOCK_NOTE_BLOCK_BELL,
                                1.0f,
                                1.5f
                        );
                    } else if (seconds <= 5 && seconds > 0) {
                        play(
                                player,
                                Sound.BLOCK_NOTE_BLOCK_PLING,
                                1.0f,
                                1.8f
                        );
                    } else if (seconds > 10) {
                        play(
                                player,
                                Sound.BLOCK_NOTE_BLOCK_PLING,
                                0.6f,
                                1.0f
                        );
                    }

                    if (seconds <= 0) {
                        stop(player);

                        play(
                                player,
                                Sound.BLOCK_ANVIL_LAND,
                                1.0f,
                                1.0f
                        );

                        player.kickPlayer(
                                ChatColor.RED + "Authentication timeout!\n"
                                        + ChatColor.GRAY
                                        + "Please join again and authenticate."
                        );
                        return;
                    }

                    remaining[0]--;
                },
                0L,
                20L
        );

        tasks.put(player.getUniqueId(), task);
    }

    private void play(
            Player player,
            Sound sound,
            float volume,
            float pitch
    ) {
        if (plugin.getConfig().getBoolean("sound.enabled", true)) {
            player.playSound(
                    player.getLocation(),
                    sound,
                    volume,
                    pitch
            );
        }
    }

    public void stop(Player player) {
        UUID uuid = player.getUniqueId();

        BukkitTask task = tasks.remove(uuid);

        if (task != null) {
            task.cancel();
        }

        BossBar bar = bars.remove(uuid);

        if (bar != null) {
            bar.removeAll();
            bar.setVisible(false);
        }
    }

    public void stopAll() {
        for (BukkitTask task : tasks.values()) {
            task.cancel();
        }

        for (BossBar bar : bars.values()) {
            bar.removeAll();
            bar.setVisible(false);
        }

        tasks.clear();
        bars.clear();
    }
}
