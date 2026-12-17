package com.bloodmoon.police;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.UUID;

public final class LoginManager implements CommandExecutor {

    private final BloodMoonPolice plugin;
    private final AuthManager authManager;
    private final BossBarManager bossBarManager;
    private final LoginAttemptManager loginAttemptManager;

    public LoginManager(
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

    @Override
    public boolean onCommand(
            CommandSender sender,
            Command command,
            String label,
            String[] args
    ) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Players only.");
            return true;
        }

        if (loginAttemptManager.isLockedOut(player.getUniqueId())) {
            loginAttemptManager.notifyLockedOut(player);
            return true;
        }

        if (args.length != 1) {
            player.sendMessage(
                    ChatColor.RED + "Usage: /login <password>"
            );
            return true;
        }

        UUID uuid = player.getUniqueId();
        String password = args[0];

        player.sendMessage(
                ChatColor.YELLOW + "Checking your password..."
        );

        authManager.loginAsync(uuid, password)
                .whenComplete((result, error) -> {

                    Bukkit.getScheduler().runTask(plugin, () -> {

                        if (!player.isOnline()) {
                            return;
                        }

                        if (error != null || result == null) {
                            plugin.getLogger().severe(
                                    "Unexpected asynchronous login failure for "
                                            + uuid + ": " + error
                            );

                            player.sendMessage(
                                    ChatColor.RED
                                            + "Login failed due to an internal error."
                            );
                            return;
                        }

                        switch (result) {

                            case SUCCESS -> {
                                authManager.authenticate(uuid);
                                loginAttemptManager.reset(uuid);
                                bossBarManager.stop(player);

                                player.sendMessage(
                                        "§8§m--------------------------------"
                                );
                                player.sendMessage("§6§l BLOODMOON SMP");
                                player.sendMessage(
                                        "§a✔ Login Successful!"
                                );
                                player.sendMessage(
                                        "§7Welcome back to BloodMoon SMP."
                                );
                                player.sendMessage(
                                        "§8§m--------------------------------"
                                );

                                TitleManager.showSuccess(player);
                                playSuccessSound(player);
                            }

                            case ALREADY_AUTHENTICATED ->
                                    player.sendMessage(
                                            ChatColor.YELLOW
                                                    + "You are already logged in."
                                    );

                            case NOT_REGISTERED ->
                                    player.sendMessage(
                                            ChatColor.RED
                                                    + "You are not registered. Use /register."
                                    );

                            case WRONG_PASSWORD ->
                                    loginAttemptManager.recordFailure(player);

                            case DATABASE_ERROR ->
                                    player.sendMessage(
                                            ChatColor.RED
                                                    + "Database error. Contact an administrator."
                                    );

                            default ->
                                    player.sendMessage(
                                            ChatColor.RED
                                                    + "Login failed."
                                    );
                        }
                    });
                });

        return true;
    }

    private void playSuccessSound(Player player) {

        if (!plugin.getConfig().getBoolean("sound.enabled", true)) {
            return;
        }

        if (player.isOnline()) {
            player.playSound(
                    player.getLocation(),
                    Sound.ENTITY_PLAYER_LEVELUP,
                    1.0f,
                    1.2f
            );
        }
    }
}
