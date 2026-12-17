package com.bloodmoon.police;

import org.bukkit.ChatColor;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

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

        AuthManager.Result result = authManager.login(
                player.getUniqueId(),
                args[0]
        );

        switch (result) {

            case SUCCESS -> {
                loginAttemptManager.reset(player.getUniqueId());
                bossBarManager.stop(player);

                player.sendMessage("§8§m--------------------------------");
                player.sendMessage("§6§l BLOODMOON SMP");
                player.sendMessage("§a✔ Login Successful!");
                player.sendMessage("§7Welcome back to BloodMoon SMP.");
                player.sendMessage("§8§m--------------------------------");

                TitleManager.showSuccess(player);
                playSuccessSound(player);
            }

            case ALREADY_AUTHENTICATED ->
                    player.sendMessage(
                            ChatColor.YELLOW + "You are already logged in."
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
                            ChatColor.RED + "Login failed."
                    );
        }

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
