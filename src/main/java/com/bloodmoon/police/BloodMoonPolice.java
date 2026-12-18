
package com.bloodmoon.police;

import org.bukkit.command.CommandExecutor;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

import java.sql.SQLException;
import java.util.Collections;

public final class BloodMoonPolice extends JavaPlugin {

    private DatabaseManager database;
    private SessionManager sessions;
    private AuthManager authManager;
    private BossBarManager bossBarManager;
    private LoginAttemptManager loginAttemptManager;
    private BackupManager backupManager;
    private MessageManager messageManager;

    @Override
    public void onEnable() {

        saveDefaultConfig();
        messageManager = new MessageManager(this);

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

        sessions = new SessionManager();

        authManager = new AuthManager(
                this,
                database,
                sessions
        );

        bossBarManager = new BossBarManager(
                this,
                authManager
        );

        loginAttemptManager = new LoginAttemptManager(
                this,
                database
        );
        loginAttemptManager.startCleanup();

        backupManager = new BackupManager(
                this,
                database
        );

        backupManager.start();

        registerCommand(
                "login",
                new LoginManager(
                        this,
                        authManager,
                        bossBarManager,
                        loginAttemptManager
                )
        );

        registerCommand(
                "register",
                new RegisterManager(
                        this,
                        authManager,
                        bossBarManager,
                        loginAttemptManager
                )
        );

        registerCommand(
                "changepassword",
                new ChangePasswordManager(
                        this,
                        authManager,
                        loginAttemptManager
                )
        );

        registerCommand(
                "authbackup",
                new BackupCommand(backupManager)
        );

        getServer().getPluginManager().registerEvents(
                new LoginListener(
                        this,
                        authManager,
                        bossBarManager,
                        loginAttemptManager
                ),
                this
        );

        getServer().getPluginManager().registerEvents(
                new MovementListener(authManager),
                this
        );

        getServer().getPluginManager().registerEvents(
                new ChatListener(this, authManager),
                this
        );

        getServer().getPluginManager().registerEvents(
                new CommandProtectionListener(this, authManager),
                this
        );

        getServer().getPluginManager().registerEvents(
                new InteractionListener(authManager),
                this
        );

        getLogger().info(
                "BloodMoonPolice enabled successfully."
        );
    }

    private void registerCommand(
            String name,
            CommandExecutor executor
    ) {

        PluginCommand command = getCommand(name);

        if (command == null) {
            throw new IllegalStateException(
                    "Command '" + name
                            + "' is missing from plugin.yml"
            );
        }

        command.setExecutor(executor);

        command.setTabCompleter(
                (sender, commandObject, alias, args) ->
                        Collections.emptyList()
        );
    }

    @Override
    public void onDisable() {

        if (backupManager != null) {
            backupManager.stop();
        }

        if (bossBarManager != null) {
            bossBarManager.stopAll();
        }

        if (loginAttemptManager != null) {
            try {
                loginAttemptManager.shutdownAndAwait();
            } catch (RuntimeException exception) {
                getLogger().severe(
                        "Could not drain login lockout operations: "
                                + exception.getMessage()
                );
                exception.printStackTrace();
            }
        }

        if (sessions != null) {
            sessions.clearAll();
        }

        if (database != null) {
            try {
                database.close();

            } catch (SQLException exception) {

                getLogger().severe(
                        "Database close failed: "
                                + exception.getMessage()
                );

                exception.printStackTrace();
            }
        }
    }

    public MessageManager getMessageManager() {
        return messageManager;
    }

    public DatabaseManager getDatabaseManager() {
        return database;
    }

    public AuthManager getAuthManager() {
        return authManager;
    }

    public SessionManager getSessionManager() {
        return sessions;
    }

    public BossBarManager getBossBarManager() {
        return bossBarManager;
    }

    public LoginAttemptManager getLoginAttemptManager() {
        return loginAttemptManager;
    }

    public BackupManager getBackupManager() {
        return backupManager;
    }
}
