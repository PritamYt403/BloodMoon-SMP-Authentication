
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
            plugin.getMessageManager().send(sender, "messages.player-only");
            return true;
        }

        if (args.length != 1) {
            plugin.getMessageManager().send(player, "messages.usage-login");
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

        String password = args[0];

        plugin.getMessageManager().send(player, "messages.checking-password");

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

                        long attemptStateVersion =
                                loginAttemptManager.beginPasswordCheck(uuid);

                        authManager.loginAsync(uuid, password)
                                .whenComplete((result, error) -> {

                                    if (error == null
                                            && result == AuthManager.Result.WRONG_PASSWORD) {
                                        loginAttemptManager.recordFailureAsync(
                                                uuid,
                                                attemptStateVersion
                                        ).whenComplete((failureResult, failureError) -> {
                                            loginAttemptManager.finishPasswordCheck(uuid);
                                            runOnMainThread(() -> {
                                                if (!isCurrentConnection(player, generation)) {
                                                    releaseRequest(uuid, requestToken);
                                                    return;
                                                }

                                                if (failureError != null) {
                                                    plugin.getLogger().severe(
                                                            "Could not record failed login attempt for "
                                                                    + uuid + ": " + failureError
                                                    );
                                                    player.kickPlayer(
                                                            ChatColor.RED
                                                                    + "Authentication temporarily unavailable.\n"
                                                                    + ChatColor.YELLOW
                                                                    + "Please contact an administrator."
                                                    );
                                                    releaseRequest(uuid, requestToken);
                                                    return;
                                                }

                                                if (failureResult == null) {
                                                    releaseRequest(uuid, requestToken);
                                                    return;
                                                }

                                                handleWrongPassword(
                                                        player,
                                                        uuid,
                                                        requestToken,
                                                        failureResult
                                                );
                                            });
                                        });
                                        return;
                                    }

                                    runOnMainThread(() -> {
                                        if (!isCurrentConnection(player, generation)) {
                                            loginAttemptManager.finishPasswordCheck(uuid);
                                            releaseRequest(uuid, requestToken);
                                            return;
                                        }

                                        if (error != null || result == null) {
                                            loginAttemptManager.finishPasswordCheck(uuid);
                                            plugin.getLogger().severe(
                                                    "Unexpected asynchronous login failure for "
                                                            + uuid + ": " + error
                                            );
                                            plugin.getMessageManager().send(player, "messages.internal-login-error");
                                            releaseRequest(uuid, requestToken);
                                            return;
                                        }

                                        handleLoginResult(
                                                player,
                                                uuid,
                                                generation,
                                                requestToken,
                                                result
                                        );
                                        loginAttemptManager.finishPasswordCheck(uuid);
                                    });
                                });
                    });
                });

        return true;
    }

    private void handleLoginResult(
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

                plugin.getMessageManager().sendLines(player, "messages.login-success",
                        "player", player.getName());

                TitleManager.showSuccess(player);
                playSuccessSound(player);

                loginAttemptManager.resetAsync(uuid, generation)
                        .whenComplete((cleared, error) -> {

                            if (error != null
                                    || !Boolean.TRUE.equals(cleared)) {
                                plugin.getLogger().severe(
                                        "Could not fully clear login lockout for "
                                                + uuid
                                );
                            }
                        });
            }

            case ALREADY_AUTHENTICATED ->
                    plugin.getMessageManager().send(player, "messages.already-logged-in");

            case NOT_REGISTERED ->
                    plugin.getMessageManager().send(player, "messages.not-registered");

            case WRONG_PASSWORD ->
                    plugin.getMessageManager().send(player, "messages.wrong-password");

            case DATABASE_ERROR ->
                    plugin.getMessageManager().send(player, "messages.database-error");

            default ->
                    plugin.getMessageManager().send(player, "messages.login-failed");
        }

        releaseRequest(uuid, requestToken);
    }

    private void handleWrongPassword(
            Player player,
            UUID uuid,
            UUID requestToken,
            LoginAttemptManager.FailureResult failureResult
    ) {
        plugin.getMessageManager().send(player, "messages.wrong-password");

        switch (failureResult.status()) {
            case ATTEMPT_RECORDED ->
                    plugin.getMessageManager().send(player, "messages.attempts-remaining",
                            "remaining", failureResult.attemptsRemaining());

            case LOCKED -> player.kickPlayer(
                    plugin.getMessageManager().get("messages.lockout-kick",
                            "seconds", failureResult.lockoutSeconds())
            );

            case UNAVAILABLE -> player.kickPlayer(
                    plugin.getMessageManager().get("messages.unavailable")
            );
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
                    Sound.ENTITY_PLAYER_LEVELUP,
                    1.0f,
                    1.2f
            );
        }
    }
}
