
package com.bloodmoon.police;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public final class TitleManager {

    private TitleManager() {
    }

    public static void showLogin(Player player) {
        player.sendTitle(
                ChatColor.GOLD + "" + ChatColor.BOLD
                        + "BLOODMOON SMP",
                ChatColor.YELLOW + "LOGIN REQUIRED "
                        + ChatColor.GRAY
                        + "Use /login <password>",
                10,
                80,
                10
        );
    }

    public static void showRegister(Player player) {
        player.sendTitle(
                ChatColor.GOLD + "" + ChatColor.BOLD
                        + "BLOODMOON SMP",
                ChatColor.GREEN + "REGISTER REQUIRED "
                        + ChatColor.GRAY
                        + "Use /register <password> <confirm>",
                10,
                80,
                10
        );
    }

    public static void showSuccess(Player player) {
        player.sendTitle(
                ChatColor.GREEN + "" + ChatColor.BOLD
                        + "AUTHENTICATION SUCCESS",
                ChatColor.GRAY + "Welcome to "
                        + ChatColor.GOLD + "BloodMoon SMP",
                10,
                50,
                10
        );
    }
}
