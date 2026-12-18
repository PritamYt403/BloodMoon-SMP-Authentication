package com.bloodmoon.police;

import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class MessageManager {
    private static final Pattern HEX_COLOR = Pattern.compile("&#([A-Fa-f0-9]{6})");

    private final BloodMoonPolice plugin;
    private YamlConfiguration messages;

    public MessageManager(BloodMoonPolice plugin) {
        this.plugin = plugin;
        File file = new File(plugin.getDataFolder(), "messages.yml");
        if (!file.exists()) {
            plugin.saveResource("messages.yml", false);
        }
        reload();
    }

    public void reload() {
        File file = new File(plugin.getDataFolder(), "messages.yml");
        messages = YamlConfiguration.loadConfiguration(file);
    }

    public String prefix() {
        return color(messages.getString("prefix",
                "&4☠ &cʙʟᴏᴏᴅᴍᴏᴏɴ &8┃ &cᴀᴜᴛʜ ɢᴜᴀʀᴅ &4☠"));
    }

    public String get(String path, Object... replacements) {
        String value = messages.getString(path, "&cMissing message: " + path);
        for (int i = 0; i + 1 < replacements.length; i += 2) {
            value = value.replace("{" + replacements[i] + "}",
                    String.valueOf(replacements[i + 1]));
        }
        return color(value);
    }

    public void send(CommandSender sender, String path, Object... replacements) {
        String value = get(path, replacements);
        if (value.isEmpty()) return;
        sender.sendMessage(color(prefix() + " &8» " + value));
    }

    public void sendLines(Player player, String path, Object... replacements) {
        List<String> lines = messages.getStringList(path);
        for (String line : lines) {
            String value = line;
            for (int i = 0; i + 1 < replacements.length; i += 2) {
                value = value.replace("{" + replacements[i] + "}",
                        String.valueOf(replacements[i + 1]));
            }
            player.sendMessage(color(value.replace("{prefix}", prefix())));
        }
    }

    public void showTitle(Player player, String path, Object... replacements) {
        String title = get("titles." + path + ".title", replacements);
        String subtitle = get("titles." + path + ".subtitle", replacements);
        int fadeIn = messages.getInt("titles." + path + ".fade-in", 10);
        int stay = messages.getInt("titles." + path + ".stay", 70);
        int fadeOut = messages.getInt("titles." + path + ".fade-out", 10);
        player.sendTitle(title, subtitle, fadeIn, stay, fadeOut);
    }

    public String color(String input) {
        if (input == null || input.isEmpty()) {
            return "";
        }

        Matcher matcher = HEX_COLOR.matcher(input);
        StringBuffer translated = new StringBuffer();

        while (matcher.find()) {
            String hex = matcher.group(1);
            StringBuilder replacement = new StringBuilder("§x");
            for (char character : hex.toCharArray()) {
                replacement.append('§').append(character);
            }
            matcher.appendReplacement(
                    translated,
                    Matcher.quoteReplacement(replacement.toString())
            );
        }
        matcher.appendTail(translated);

        return ChatColor.translateAlternateColorCodes('&', translated.toString());
    }

    public String bossbarTitle(String path, Object... replacements) {
        return get("bossbar.titles." + path, replacements);
    }

    public org.bukkit.boss.BarColor bossbarColor() {
        try {
            return org.bukkit.boss.BarColor.valueOf(
                    messages.getString("bossbar.color", "RED").toUpperCase());
        } catch (IllegalArgumentException exception) {
            plugin.getLogger().warning("Invalid bossbar.color in messages.yml; using RED.");
            return org.bukkit.boss.BarColor.RED;
        }
    }

    public org.bukkit.boss.BarStyle bossbarStyle() {
        try {
            return org.bukkit.boss.BarStyle.valueOf(
                    messages.getString("bossbar.style", "SOLID").toUpperCase());
        } catch (IllegalArgumentException exception) {
            plugin.getLogger().warning("Invalid bossbar.style in messages.yml; using SOLID.");
            return org.bukkit.boss.BarStyle.SOLID;
        }
    }
}
