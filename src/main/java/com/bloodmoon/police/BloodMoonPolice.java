
package com.bloodmoon.police;

import org.bukkit.command.CommandExecutor;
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

        // Initialize database safely
        try {
            database = new DatabaseManager(this);
        } catch (Exception exception) {
            getLogger().severe(
                    "Could not safely open authentication database."
            );
            exception.printStackTrace();

            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        // Initialize managers
        sessions = new SessionManager();
        authManager = new AuthManager(database, sessions);
        bossBarManager = new BossBarManager(this, authManager);

        // Register commands
        registerCommand(
                "login",
                new LoginManager(authManager, bossBarManager)
        );

        registerCommand(
                "register",
                new RegisterManager(authManager, bossBarManager)
        );

        registerCommand(
                "changepassword",
                new ChangePasswordManager(authManager)
        );

        // Register login listener
        getServer().getPluginManager().registerEvents(
                new LoginListener(this, authManager, bossBarManager),
                this
        );

        // Register authentication protection listener
        getServer().getPluginManager().registerEvents(
                new RegisterListener(authManager),
                this
        );

        getLogger().info("BloodMoonPolice enabled successfully.");
    }

    private void registerCommand(
            String name,
            CommandExecutor executor
    ) {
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

        // Stop all bossbars and their tasks
        if (bossBarManager != null) {
            bossBarManager.stopAll();
        }

        // Clear all authenticated sessions
        if (sessions != null) {
            sessions.clearAll();
        }

        // Safely close database
        if (database != null) {
            try {
                database.close();
                getLogger().info(
                        "Authentication database closed successfully."
                );
            } catch (SQLException exception) {
                getLogger().severe(
                        "Database close failed: "
                                + exception.getMessage()
                );
                exception.printStackTrace();
            }
        }
    }

    // Database getter
    public DatabaseManager getDatabaseManager() {
        return database;
    }

    // Authentication manager getter
    public AuthManager getAuthManager() {
        return authManager;
    }

    // Session manager getter
    public SessionManager getSessionManager() {
        return sessions;
    }

    // Bossbar manager getter
    public BossBarManager getBossBarManager() {
        return bossBarManager;
    }
}
