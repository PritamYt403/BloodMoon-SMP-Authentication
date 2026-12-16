
package com.bloodmoon.police;

import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class RegisterManager implements CommandExecutor {

    private final AuthManager authManager;

    public RegisterManager(AuthManager authManager) {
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

        if (args.length != 2) {
            player.sendMessage(
                    ChatColor.RED + "Usage: /register <password> <confirm>"
            );
            return true;
        }

        if (!args[0].equals(args[1])) {
            player.sendMessage(
                    ChatColor.RED + "Passwords do not match."
            );
            return true;
        }

        AuthManager.Result result = authManager.register(
                player.getUniqueId(),
                player.getName(),
                args[0]
        );

        switch (result) {

            case SUCCESS -> {
                player.sendMessage(
                        ChatColor.GREEN + "Registration successful!"
                );

                player.sendTitle(
                        ChatColor.GREEN + "REGISTERED",
                        ChatColor.GRAY + "Welcome to BloodMoon SMP",
                        10, 40, 10
                );
            }

            case INVALID_PASSWORD ->
                    player.sendMessage(ChatColor.RED
                            + "Password must be at least 8 characters.");

            case ALREADY_REGISTERED ->
                    player.sendMessage(ChatColor.RED
                            + "You already have an account. Use /login.");

            case ALREADY_AUTHENTICATED ->
                    player.sendMessage(ChatColor.YELLOW
                            + "You are already authenticated.");

            case DATABASE_ERROR ->
                    player.sendMessage(ChatColor.RED
                            + "Database error. Contact an administrator.");

            default ->
                    player.sendMessage(ChatColor.RED
                            + "Registration failed.");
        }

        return true;
    }
}
