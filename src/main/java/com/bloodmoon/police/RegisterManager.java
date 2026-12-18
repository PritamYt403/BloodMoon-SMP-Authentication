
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
            sender.sendMessage("Players only.");
            return true;
        }

        if (args.length != 2) {
            player.sendMessage(
                    ChatColor.RED
                            + "Usage: /register <password> <confirm>"
            );
            return true;
        }

        if (!args[0].equals(args[1])) {
            player.sendMessage(
                    ChatColor.RED + "Passwords do not match."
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
                            + "An authentication request is already processing."
            );
            return true;
        }

        String username = player.getName();
        String password = args[0];

        player.sendMessage(
                ChatColor.YELLOW + "Checking registration..."
        );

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

                            player.sendMessage(
                                    ChatColor.RED
                                            + "Authentication is temporarily unavailable."
                            );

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

                                    player.sendMessage(
                                            ChatColor.RED
                                                    + "Registration failed due to an internal error."
                                    );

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

                player.sendMessage(
                        "§8§m--------------------------------"
                );
                player.sendMessage("§6§l BLOODMOON SMP");
                player.sendMessage(
                        "§a✔ Registration Successful!"
                );
                player.sendMessage(
                        "§7Your account has been created."
                );
                player.sendMessage(
                        "§7Enjoy playing on BloodMoon SMP!"
                );
                player.sendMessage(
                        "§8§m--------------------------------"
                );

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
                    player.sendMessage(
                            ChatColor.RED
                                    + "Password must be at least 8 characters."
                    );

            case ALREADY_REGISTERED ->
                    player.sendMessage(
                            ChatColor.RED
                                    + "You already have an account. Use /login."
                    );

            case ALREADY_AUTHENTICATED ->
                    player.sendMessage(
                            ChatColor.YELLOW
                                    + "You are already authenticated."
                    );

            case DATABASE_ERROR ->
                    player.sendMessage(
                            ChatColor.RED
                                    + "Database error. Contact an administrator."
                    );

            default ->
                    player.sendMessage(
                            ChatColor.RED + "Registration failed."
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
                    Sound.UI_TOAST_CHALLENGE_COMPLETE,
                    1.0f,
                    1.0f
            );
        }
    }
}
