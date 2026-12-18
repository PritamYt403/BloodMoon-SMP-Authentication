package com.bloodmoon.police;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerCommandSendEvent;

import java.util.Locale;
import java.util.Set;

public final class CommandProtectionListener implements Listener {

    private final BloodMoonPolice plugin;
    private final AuthManager authManager;

    private static final Set<String> ALLOWED_COMMANDS = Set.of(
            "login",
            "register",
            "changepassword",
            "changepass"
    );

    public CommandProtectionListener(
            BloodMoonPolice plugin,
            AuthManager authManager
    ) {
        this.plugin = plugin;
        this.authManager = authManager;
    }

    private boolean isLocked(Player player) {
        return !authManager.isAuthenticated(player.getUniqueId());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();

        if (!isLocked(player)) {
            return;
        }

        String message = event.getMessage();

        if (message == null || !message.startsWith("/")) {
            event.setCancelled(true);
            return;
        }

        String commandLine = message.substring(1).trim();

        if (commandLine.isEmpty()) {
            event.setCancelled(true);
            return;
        }

        String command = commandLine
                .split("\\s+", 2)[0]
                .toLowerCase(Locale.ROOT);

        if (!ALLOWED_COMMANDS.contains(command)) {
            event.setCancelled(true);
            plugin.getMessageManager().send(player, "messages.chat-blocked");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCommandSend(PlayerCommandSendEvent event) {
        Player player = event.getPlayer();

        if (!isLocked(player)) {
            return;
        }

        event.getCommands().removeIf(command ->
                !ALLOWED_COMMANDS.contains(command.toLowerCase(Locale.ROOT))
        );
    }
}
