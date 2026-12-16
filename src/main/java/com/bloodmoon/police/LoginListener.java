
package com.bloodmoon.police;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitRunnable;

import java.sql.SQLException;

public final class LoginListener implements Listener {

    private final BloodMoonPolice plugin;
    private final AuthManager authManager;
    private final BossBarManager bossBarManager;

    public LoginListener(
            BloodMoonPolice plugin,
            AuthManager authManager,
            BossBarManager bossBarManager
    ) {
        this.plugin = plugin;
        this.authManager = authManager;
        this.bossBarManager = bossBarManager;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();

        new BukkitRunnable() {
            @Override
            public void run() {
                if (!player.isOnline()) {
                    cancel();
                    return;
                }

                try {
                    boolean registered = plugin
                            .getDatabaseManager()
                            .accountExists(player.getUniqueId());

                    if (registered) {
                        player.sendMessage(ChatColor.RED
                                + "Please login using /login <password>");
                        TitleManager.showLogin(player);
                    } else {
                        player.sendMessage(ChatColor.GREEN
                                + "Please register using /register <password> <confirm>");
                        TitleManager.showRegister(player);
                    }

                    bossBarManager.start(player, registered);

                } catch (SQLException exception) {
                    plugin.getLogger().severe(
                            "Could not check account for " + player.getUniqueId()
                    );

                    player.kickPlayer(
                            ChatColor.RED + "Authentication database unavailable."
                    );
                }
            }
        }.runTask(plugin);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();

        authManager.logout(player.getUniqueId());
        bossBarManager.stop(player);
    }
}
