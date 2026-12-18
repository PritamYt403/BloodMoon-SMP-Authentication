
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

        UUID uuid = player.getUniqueId();

        int timeoutSeconds = Math.max(
                1,
                plugin.getConfig().getInt("auth.timeout-seconds", 60)
        );

        String action = registered ? "log in" : "register";

        BossBar bar = Bukkit.createBossBar(
                createTitle(timeoutSeconds, action),
                BarColor.YELLOW,
                BarStyle.SOLID
        );

        bar.setProgress(1.0);
        bar.setVisible(true);
        bar.addPlayer(player);

        bars.put(uuid, bar);

        final int[] remaining = {timeoutSeconds};

        updateBossBar(bar, remaining[0], timeoutSeconds, action);

        BukkitTask task = Bukkit.getScheduler().runTaskTimer(
                plugin,
                () -> {
                    if (!player.isOnline()) {
                        stop(player);
                        return;
                    }

                    if (authManager.isAuthenticated(uuid)) {
                        stop(player);
                        return;
                    }

                    remaining[0]--;

                    if (remaining[0] <= 0) {
                        stop(player);

                        playSound(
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

                    updateBossBar(
                            bar,
                            remaining[0],
                            timeoutSeconds,
                            action
                    );

                    if (remaining[0] == 10) {
                        playSound(
                                player,
                                Sound.BLOCK_NOTE_BLOCK_BELL,
                                1.0f,
                                1.5f
                        );
                    } else if (remaining[0] <= 5) {
                        playSound(
                                player,
                                Sound.BLOCK_NOTE_BLOCK_PLING,
                                1.0f,
                                1.8f
                        );
                    } else {
                        // A quiet tick keeps the player aware of each
                        // remaining second without overpowering the warning.
                        playSound(
                                player,
                                Sound.BLOCK_NOTE_BLOCK_PLING,
                                0.35f,
                                1.2f
                        );
                    }
                },
                20L,
                20L
        );

        tasks.put(uuid, task);
    }

    private String createTitle(int seconds, String action) {
        return ChatColor.GOLD + "" + ChatColor.BOLD
                + "BLOODMOON "
                + ChatColor.WHITE + "➜ "
                + ChatColor.GRAY + "You have "
                + ChatColor.YELLOW + ChatColor.BOLD
                + seconds
                + ChatColor.GRAY + " seconds left to "
                + ChatColor.YELLOW + action
                + ChatColor.GRAY + ".";
    }

    private void updateBossBar(
            BossBar bar,
            int seconds,
            int totalSeconds,
            String action
    ) {
        bar.setTitle(createTitle(seconds, action));

        double progress = seconds / (double) totalSeconds;

        bar.setProgress(
                Math.max(0.0, Math.min(1.0, progress))
        );
    }

    private void playSound(
            Player player,
            Sound sound,
            float volume,
            float pitch
    ) {
        if (player.isOnline()
                && plugin.getConfig().getBoolean("sound.enabled", true)) {

            player.playSound(
                    player.getLocation(),
                    sound,
                    volume,
                    pitch
            );
        }
    }

    public void stop(Player player) {
        stop(player.getUniqueId());
    }

    public void stop(UUID uuid) {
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
