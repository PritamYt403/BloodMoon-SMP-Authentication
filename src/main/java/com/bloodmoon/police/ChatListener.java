
package com.bloodmoon.police;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;

public final class ChatListener implements Listener {

    private final BloodMoonPolice plugin;
    private final AuthManager authManager;

    public ChatListener(
            BloodMoonPolice plugin,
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
                        plugin.getMessageManager().get("messages.chat-blocked")
                );
            }
        });
    }
}
