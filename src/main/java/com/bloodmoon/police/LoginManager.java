
package com.bloodmoon.police;

import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class LoginManager implements CommandExecutor {

    private final AuthManager authManager;

    public LoginManager(AuthManager authManager) {
        this.authManager = authManager;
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

        if (args.length != 1) {
            player.sendMessage(ChatColor.RED + "Usage: /login <password>");
            return true;
        }

        AuthManager.Result result =
                authManager.login(player.getUniqueId(), args[0]);

        switch (result) {

            case SUCCESS -> {
                player.sendMessage(
                        ChatColor.GREEN + "You have successfully logged in!"
                );
                player.sendTitle(
                        ChatColor.GREEN + "LOGIN SUCCESS",
                        ChatColor.GRAY + "Welcome to BloodMoon SMP",
                        10, 40, 10
                );
            }

            case ALREADY_AUTHENTICATED ->
                    player.sendMessage(ChatColor.YELLOW
                            + "You are already logged in.");

            case NOT_REGISTERED ->
                    player.sendMessage(ChatColor.RED
                            + "You are not registered. Use /register.");

            case WRONG_PASSWORD ->
                    player.sendMessage(ChatColor.RED
                            + "Incorrect password.");

            case DATABASE_ERROR ->
                    player.sendMessage(ChatColor.RED
                            + "Database error. Contact an administrator.");

            default ->
                    player.sendMessage(ChatColor.RED
                            + "Login failed.");
        }

        return true;
    }
}
