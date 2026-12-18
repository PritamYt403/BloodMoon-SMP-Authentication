package com.bloodmoon.police;

import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.entity.Player;

public final class TitleManager {
    private TitleManager() {}

    private static MessageManager messages() {
        BloodMoonPolice plugin = JavaPlugin.getPlugin(BloodMoonPolice.class);
        return plugin.getMessageManager();
    }

    public static void showLogin(Player player) {
        messages().showTitle(player, "login");
    }

    public static void showRegister(Player player) {
        messages().showTitle(player, "register");
    }

    public static void showSuccess(Player player) {
        messages().showTitle(player, "success");
    }
}
