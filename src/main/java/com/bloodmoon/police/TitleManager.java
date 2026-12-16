
package com.bloodmoon.police;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public final class TitleManager {

    private TitleManager() {
    }

    public static void showLogin(Player player) {
        player.sendTitle(
                ChatColor.RED + "LOGIN REQUIRED",
                ChatColor.GRAY + "Use /login <password>",
                10, 40, 10
        );
    }

    public static void showRegister(Player player) {
        player.sendTitle(
                ChatColor.GREEN + "REGISTER REQUIRED",
                ChatColor.GRAY + "Use /register <password> <confirm>",
                10, 40, 10
        );
    }

    public static void showSuccess(Player player) {
        player.sendTitle(
                ChatColor.GREEN + "AUTHENTICATED",
                ChatColor.GRAY + "Welcome to BloodMoon SMP",
                10, 40, 10
        );
    }
}
