
package com.bloodmoon.police;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.UUID;

public final class RegisterManager implements CommandExecutor {

    private final BloodMoonPolice plugin;
    private final AuthManager authManager;
    private final BossBarManager bossBarManager;
    private final LoginAttemptManager loginAttemptManager;

    public RegisterManager(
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
            plugin.getMessageManager().send(sender, "messages.player-only");
            return true;
        }

        if (args.length != 2) {
            plugin.getMessageManager().send(player, "messages.usage-register");
            return true;
        }

        if (!args[0].equals(args[1])) {
            plugin.getMessageManager().send(player, "messages.registration-password-mismatch");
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

        String username = player.getName();
        String password = args[0];

        plugin.getMessageManager().send(player, "messages.checking-registration");

        loginAttemptManager.checkLockoutAsync(uuid)
                .whenComplete((lockoutStatus, lockoutError) -> {

                    runOnMainThread(() -> {

                        if (!isCurrentConnection(player, generation)) {
                            releaseRequest(uuid, requestToken);
                            return;
                        }

                        if (lockoutError != null || lockoutStatus == null) {
                            plugin.getLogger().severe(
                                    "Unexpected lockout check failure for "
                                            + uuid + ": " + lockoutError
                            );

                            plugin.getMessageManager().send(player, "messages.unavailable");

                            releaseRequest(uuid, requestToken);
                            return;
                        }

                        if (lockoutStatus
                                == LoginAttemptManager.LockoutStatus.LOCKED
                                || lockoutStatus
                                == LoginAttemptManager.LockoutStatus.UNAVAILABLE) {

                            loginAttemptManager.notifyLockedOut(player);
                            releaseRequest(uuid, requestToken);
                            return;
                        }

                        authManager.registerAsync(
                                uuid,
                                username,
                                password
                        ).whenComplete((result, error) -> {

                            runOnMainThread(() -> {

                                if (!isCurrentConnection(player, generation)) {
                                    releaseRequest(uuid, requestToken);
                                    return;
                                }

                                if (error != null || result == null) {
                                    plugin.getLogger().severe(
                                            "Unexpected asynchronous registration failure for "
                                                    + uuid + ": " + error
                                    );

                                    plugin.getMessageManager().send(player, "messages.internal-register-error");

                                    releaseRequest(uuid, requestToken);
                                    return;
                                }

                                handleRegistrationResult(
                                        player,
                                        uuid,
                                        generation,
                                        requestToken,
                                        result
                                );
                            });
                        });
                    });
                });

        return true;
    }

    private void handleRegistrationResult(
            Player player,
            UUID uuid,
            long generation,
            UUID requestToken,
            AuthManager.Result result
    ) {
        if (!isCurrentConnection(player, generation)) {
            releaseRequest(uuid, requestToken);
            return;
        }

        switch (result) {

            case SUCCESS -> {
                authManager.authenticate(uuid);
                bossBarManager.stop(player);

                plugin.getMessageManager().sendLines(player, "messages.register-success",
                        "player", player.getName());

                TitleManager.showSuccess(player);
                playSuccessSound(player);

                // A successful registration starts with a clean login-attempt state.
                loginAttemptManager.resetAsync(uuid, generation)
                        .whenComplete((cleared, error) -> {
                            if (error != null || !Boolean.TRUE.equals(cleared)) {
                                plugin.getLogger().severe(
                                        "Could not fully clear login lockout after registration for "
                                                + uuid
                                );
                            }
                        });
            }

            case INVALID_PASSWORD ->
                    plugin.getMessageManager().send(player, "messages.password-too-short");

            case ALREADY_REGISTERED ->
                    plugin.getMessageManager().send(player, "messages.already-registered");

            case ALREADY_AUTHENTICATED ->
                    plugin.getMessageManager().send(player, "messages.already-authenticated");

            case DATABASE_ERROR ->
                    plugin.getMessageManager().send(player, "messages.database-error");

            default ->
                    plugin.getMessageManager().send(player, "messages.registration-failed");
        }

        releaseRequest(uuid, requestToken);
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

        Bukkit.getScheduler().runTask(plugin, task);
    }

    private void playSuccessSound(Player player) {

        if (!plugin.getConfig().getBoolean("sound.enabled", true)) {
            return;
        }

        if (player.isOnline()) {
            player.playSound(
                    player.getLocation(),
                    Sound.UI_TOAST_CHALLENGE_COMPLETE,
                    1.0f,
                    1.0f
            );
        }
    }
}
