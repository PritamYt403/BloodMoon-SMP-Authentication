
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
            plugin.getMessageManager().send(sender, "messages.player-only");
            return true;
        }

        if (args.length != 2) {
            plugin.getMessageManager().send(player, "messages.usage-change-password");
            return true;
        }

        UUID uuid = player.getUniqueId();

        long generation =
                loginAttemptManager.getConnectionGeneration(uuid);

        UUID requestToken =
                loginAttemptManager.beginAttempt(uuid);

        if (requestToken == null) {
            plugin.getMessageManager().send(player, "messages.request-processing");
            return true;
        }

        String oldPassword = args[0];
        String newPassword = args[1];

        plugin.getMessageManager().send(player, "messages.changing-password");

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

                    plugin.getMessageManager().send(player, "messages.internal-password-error");

                    releaseRequest(uuid, requestToken);
                    return;
                }

                try {
                    switch (result) {

                        case SUCCESS -> {
                            plugin.getMessageManager().sendLines(player, "messages.password-changed");
                        }

                        case NOT_AUTHENTICATED ->
                                plugin.getMessageManager().send(player, "messages.password-change-not-authenticated");

                        case WRONG_PASSWORD ->
                                plugin.getMessageManager().send(player, "messages.old-password-wrong");

                        case INVALID_PASSWORD ->
                                plugin.getMessageManager().send(player, "messages.new-password-invalid");

                        case SAME_PASSWORD ->
                                plugin.getMessageManager().send(player, "messages.same-password");

                        case NOT_REGISTERED ->
                                plugin.getMessageManager().send(player, "messages.account-not-found");

                        case DATABASE_ERROR ->
                                plugin.getMessageManager().send(player, "messages.password-update-failed");

                        default ->
                                plugin.getMessageManager().send(player, "messages.password-change-failed");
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
