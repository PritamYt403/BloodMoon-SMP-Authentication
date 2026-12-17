
package com.bloodmoon.police;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.Plugin;

public final class BackupCommand implements CommandExecutor {

    private final BackupManager backupManager;

    public BackupCommand(BackupManager backupManager) {
        this.backupManager = backupManager;
    }

    @Override
    public boolean onCommand(
            CommandSender sender,
            Command command,
            String label,
            String[] args
    ) {

        if (!sender.hasPermission("bloodmoonpolice.admin")) {
            sender.sendMessage(
                    ChatColor.RED + "You don't have permission."
            );
            return true;
        }

        Plugin plugin = Bukkit.getPluginManager()
                .getPlugin("BloodMoonPolice");

        if (plugin == null || !plugin.isEnabled()) {
            sender.sendMessage(
                    ChatColor.RED
                            + "BloodMoonPolice plugin is not available."
            );
            return true;
        }

        sender.sendMessage(
                ChatColor.YELLOW + "Creating database backup..."
        );

        Bukkit.getScheduler().runTaskAsynchronously(
                plugin,
                () -> {

                    try {
                        var backupPath = backupManager.createBackup();

                        Bukkit.getScheduler().runTask(
                                plugin,
                                () -> sender.sendMessage(
                                        ChatColor.GREEN
                                                + "Backup created and verified: "
                                                + backupPath.getFileName()
                                )
                        );

                    } catch (Exception exception) {

                        plugin.getLogger().severe(
                                "Manual database backup failed: "
                                        + exception.getMessage()
                        );

                        exception.printStackTrace();

                        Bukkit.getScheduler().runTask(
                                plugin,
                                () -> sender.sendMessage(
                                        ChatColor.RED
                                                + "Backup failed. Check server console."
                                )
                        );
                    }
                }
        );

        return true;
    }
}
