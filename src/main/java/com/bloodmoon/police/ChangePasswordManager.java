
package com.bloodmoon.police;

import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class ChangePasswordManager implements CommandExecutor {

    private final AuthManager authManager;

    public ChangePasswordManager(AuthManager authManager) {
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
                    ChatColor.RED
                            + "Usage: /changepassword <old> <new>"
            );
            return true;
        }

        AuthManager.Result result = authManager.changePassword(
                player.getUniqueId(),
                args[0],
                args[1]
        );

        switch (result) {

            case SUCCESS -> {
                player.sendMessage(
                        ChatColor.GREEN
                                + "Password changed successfully!"
                );

                player.sendMessage(
                        ChatColor.GRAY
                                + "Your new password is now active."
                );
            }

            case NOT_AUTHENTICATED ->
                    player.sendMessage(ChatColor.RED
                            + "Please login before changing your password.");

            case WRONG_PASSWORD ->
                    player.sendMessage(ChatColor.RED
                            + "Your old password is incorrect.");

            case INVALID_PASSWORD ->
                    player.sendMessage(ChatColor.RED
                            + "New password must be at least 8 characters.");

            case SAME_PASSWORD ->
                    player.sendMessage(ChatColor.RED
                            + "New password must be different from old password.");

            case NOT_REGISTERED ->
                    player.sendMessage(ChatColor.RED
                            + "Account not found.");

            case DATABASE_ERROR ->
                    player.sendMessage(ChatColor.RED
                            + "Password update failed. Your old password remains unchanged.");

            default ->
                    player.sendMessage(ChatColor.RED
                            + "Password change failed.");
        }

        return true;
    }
}
