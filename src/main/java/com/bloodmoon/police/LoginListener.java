
package com.bloodmoon.police;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.sql.SQLException;
import java.util.UUID;

public final class LoginListener implements Listener {

    private final BloodMoonPolice plugin;
    private final AuthManager authManager;
    private final BossBarManager bossBarManager;
    private final LoginAttemptManager loginAttemptManager;

    public LoginListener(
            BloodMoonPolice plugin,
            AuthManager authManager,
            BossBarManager bossBarManager,
            LoginAttemptManager loginAttemptManager
    ) {
        this.plugin = plugin;
        this.authManager = authManager;
        this.bossBarManager = bossBarManager;
        this.loginAttemptManager = loginAttemptManager;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {

        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();

        long generation =
                loginAttemptManager.startConnection(uuid);

        Bukkit.getScheduler().runTaskAsynchronously(
                plugin,
                () -> {

                    boolean registered;

                    try {
                        registered = plugin.getDatabaseManager()
                                .accountExists(uuid);

                    } catch (SQLException exception) {

                        plugin.getLogger().severe(
                                "Could not check authentication account for "
                                        + uuid
                        );

                        exception.printStackTrace();

                        runOnMainThread(() -> {

                            if (isCurrentJoin(player, generation)) {
                                player.kickPlayer(
                                        ChatColor.RED
                                                + "Authentication database unavailable."
                                );
                            }
                        });

                        return;
                    }

                    runOnMainThread(() -> {

                        if (!isCurrentJoin(player, generation)) {
                            return;
                        }

                        if (authManager.isAuthenticated(uuid)) {
                            return;
                        }

                        int timeoutSeconds = Math.max(
                                1,
                                plugin.getConfig().getInt(
                                        "auth.timeout-seconds",
                                        60
                                )
                        );

                        if (registered) {

                            player.sendMessage(
                                    ChatColor.GOLD
                                            + "" + ChatColor.BOLD
                                            + "BLOODMOON SMP"
                            );

                            player.sendMessage(
                                    ChatColor.YELLOW
                                            + "➜ You have "
                                            + ChatColor.WHITE
                                            + ChatColor.BOLD
                                            + timeoutSeconds
                                            + " seconds "
                                            + ChatColor.YELLOW
                                            + "to login."
                            );

                            player.sendMessage(
                                    ChatColor.GRAY
                                            + "➜ Use "
                                            + ChatColor.YELLOW
                                            + "/login <password>"
                                            + ChatColor.GRAY
                                            + " to continue."
                            );

                            TitleManager.showLogin(player);

                        } else {

                            player.sendMessage(
                                    ChatColor.GOLD
                                            + "" + ChatColor.BOLD
                                            + "BLOODMOON SMP"
                            );

                            player.sendMessage(
                                    ChatColor.GREEN
                                            + "➜ You have "
                                            + ChatColor.WHITE
                                            + ChatColor.BOLD
                                            + timeoutSeconds
                                            + " seconds "
                                            + ChatColor.GREEN
                                            + "to register."
                            );

                            player.sendMessage(
                                    ChatColor.GRAY
                                            + "➜ Use "
                                            + ChatColor.YELLOW
                                            + "/register <password> <confirm>"
                                            + ChatColor.GRAY
                                            + " to continue."
                            );

                            TitleManager.showRegister(player);
                        }

                        bossBarManager.start(player, registered);
                    });
                }
        );
    }

    private boolean isCurrentJoin(
            Player player,
            long generation
    ) {
        return plugin.isEnabled()
                && player.isOnline()
                && loginAttemptManager.isCurrentConnection(
                        player.getUniqueId(),
                        generation
                );
    }

    private void runOnMainThread(Runnable task) {

        if (!plugin.isEnabled()) {
            return;
        }

        Bukkit.getScheduler().runTask(plugin, task);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {

        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();

        loginAttemptManager.invalidateConnection(uuid);

        // Keep any in-flight authentication request reserved until its
        // async callback finishes. This prevents reconnects from starting
        // overlapping BCrypt/database work for the same UUID.

        authManager.logout(uuid);
        bossBarManager.stop(uuid);
    }
}
