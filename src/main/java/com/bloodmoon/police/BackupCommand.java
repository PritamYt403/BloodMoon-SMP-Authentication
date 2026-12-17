
package com.bloodmoon.police;

import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;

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

        sender.sendMessage(
                ChatColor.YELLOW + "Creating database backup..."
        );

        org.bukkit.Bukkit.getScheduler().runTaskAsynchronously(
                org.bukkit.Bukkit.getPluginManager()
                        .getPlugin("BloodMoonPolice"),
                () -> {
                    try {
                        var path = backupManager.createBackup();

                        sender.sendMessage(
                                ChatColor.GREEN
                                        + "Backup created and verified: "
                                        + path.getFileName()
                        );

                    } catch (Exception exception) {
                        sender.sendMessage(
                                ChatColor.RED
                                        + "Backup failed. Check server console."
                        );

                        exception.printStackTrace();
                    }
                }
        );

        return true;
    }
}
