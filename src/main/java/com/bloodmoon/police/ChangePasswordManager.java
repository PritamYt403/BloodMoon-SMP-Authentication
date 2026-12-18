
package com.bloodmoon.police;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.IllegalPluginAccessException;

import java.util.UUID;

public final class ChangePasswordManager implements CommandExecutor {

    private final BloodMoonPolice plugin;
    private final AuthManager authManager;
    private final LoginAttemptManager loginAttemptManager;

    public ChangePasswordManager(
            BloodMoonPolice plugin,
            AuthManager authManager,
            LoginAttemptManager loginAttemptManager
    ) {
        this.plugin = plugin;
        this.authManager = authManager;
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

        if (args.length != 2) {
            player.sendMessage(
                    ChatColor.RED
                            + "Usage: /changepassword <old> <new>"
            );
            return true;
        }

        UUID uuid = player.getUniqueId();

        long generation =
                loginAttemptManager.getConnectionGeneration(uuid);

        UUID requestToken =
                loginAttemptManager.beginAttempt(uuid);

        if (requestToken == null) {
            player.sendMessage(
                    ChatColor.YELLOW
                            + "Another authentication request is already processing."
            );
            return true;
        }

        String oldPassword = args[0];
        String newPassword = args[1];

        player.sendMessage(
                ChatColor.YELLOW + "Changing your password..."
        );

        authManager.changePasswordAsync(
                uuid,
                oldPassword,
                newPassword
        ).whenComplete((result, error) -> {

            runOnMainThread(() -> {

                if (!isCurrentConnection(player, generation)) {
                    releaseRequest(uuid, requestToken);
                    return;
                }

                if (error != null || result == null) {
                    plugin.getLogger().severe(
                            "Unexpected asynchronous password change failure for "
                                    + uuid + ": " + error
                    );

                    player.sendMessage(
                            ChatColor.RED
                                    + "Password change failed due to an internal error."
                    );

                    releaseRequest(uuid, requestToken);
                    return;
                }

                try {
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
                                player.sendMessage(
                                        ChatColor.RED
                                                + "Please login before changing your password."
                                );

                        case WRONG_PASSWORD ->
                                player.sendMessage(
                                        ChatColor.RED
                                                + "Your old password is incorrect."
                                );

                        case INVALID_PASSWORD ->
                                player.sendMessage(
                                        ChatColor.RED
                                                + "New password must be at least 8 characters."
                                );

                        case SAME_PASSWORD ->
                                player.sendMessage(
                                        ChatColor.RED
                                                + "New password must be different from old password."
                                );

                        case NOT_REGISTERED ->
                                player.sendMessage(
                                        ChatColor.RED
                                                + "Account not found."
                                );

                        case DATABASE_ERROR ->
                                player.sendMessage(
                                        ChatColor.RED
                                                + "Password update failed. Your old password remains unchanged."
                                );

                        default ->
                                player.sendMessage(
                                        ChatColor.RED
                                                + "Password change failed."
                                );
                    }

                } finally {
                    releaseRequest(uuid, requestToken);
                }
            });
        });

        return true;
    }

    private void releaseRequest(
            UUID uuid,
            UUID requestToken
    ) {
        loginAttemptManager.endAttempt(uuid, requestToken);
    }

    private boolean isCurrentConnection(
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

        try {
            Bukkit.getScheduler().runTask(plugin, task);

        } catch (IllegalPluginAccessException exception) {
            plugin.getLogger().warning(
                    "Could not schedule password change response: "
                            + exception.getMessage()
            );
        }
    }
}
