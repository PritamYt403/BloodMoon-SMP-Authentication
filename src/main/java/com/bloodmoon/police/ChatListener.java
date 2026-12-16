
package com.bloodmoon.police;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class ChatListener implements Listener {

    private final JavaPlugin plugin;
    private final AuthManager authManager;

    public ChatListener(
            JavaPlugin plugin,
            AuthManager authManager
    ) {
        this.plugin = plugin;
        this.authManager = authManager;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();

        if (authManager.isAuthenticated(player.getUniqueId())) {
            return;
        }

        event.setCancelled(true);

        // Send the warning on the main server thread.
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (player.isOnline()
                    && !authManager.isAuthenticated(player.getUniqueId())) {
                player.sendMessage(
                        "§c[BLOODMOON] §fPlease login or register first."
                );
            }
        });
    }
}
