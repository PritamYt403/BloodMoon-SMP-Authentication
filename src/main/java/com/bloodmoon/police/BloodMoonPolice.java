
package com.bloodmoon.police;

import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

import java.sql.SQLException;

public final class BloodMoonPolice extends JavaPlugin {

    private DatabaseManager database;
    private SessionManager sessions;
    private AuthManager authManager;
    private BossBarManager bossBarManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        try {
            database = new DatabaseManager(this);
        } catch (Exception exception) {
            getLogger().severe("Could not safely open authentication database.");
            exception.printStackTrace();
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        sessions = new SessionManager();
        authManager = new AuthManager(database, sessions);
        bossBarManager = new BossBarManager(this, authManager);

        registerCommand("login", new LoginManager(authManager));
        registerCommand("register", new RegisterManager(authManager));
        registerCommand("changepassword",
                new ChangePasswordManager(authManager));

        getServer().getPluginManager().registerEvents(
                new LoginListener(this, authManager, bossBarManager),
                this
        );

        getServer().getPluginManager().registerEvents(
                new RegisterListener(authManager),
                this
        );

        getLogger().info("BloodMoonPolice enabled.");
    }

    private void registerCommand(String name,
                                 org.bukkit.command.CommandExecutor executor) {
        PluginCommand command = getCommand(name);

        if (command == null) {
            throw new IllegalStateException(
                    "Command '" + name + "' is missing from plugin.yml"
            );
        }

        command.setExecutor(executor);
    }

    @Override
    public void onDisable() {
        if (bossBarManager != null) {
            bossBarManager.stopAll();
        }

        if (sessions != null) {
            sessions.clearAll();
        }

        if (database != null) {
            try {
                database.close();
            } catch (SQLException exception) {
                getLogger().severe("Database close failed: "
                        + exception.getMessage());
            }
        }
    }

    public AuthManager getAuthManager() {
        return authManager;
    }

    public BossBarManager getBossBarManager() {
        return bossBarManager;
    }
}
