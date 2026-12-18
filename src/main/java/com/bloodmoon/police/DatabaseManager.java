
public DatabaseManager(JavaPlugin plugin)
        throws SQLException, IOException {

    this.plugin = plugin;

    Path folder = plugin.getDataFolder()
            .toPath()
            .resolve("database");

    Files.createDirectories(folder);

    databasePath = folder.resolve("auth.db");

    try {
        connect();
        initializeDatabase();

    } catch (SQLException | IOException | RuntimeException exception) {

        if (connection != null) {
            try {
                if (!connection.isClosed()) {
                    connection.close();
                }
            } catch (SQLException closeException) {
                exception.addSuppressed(closeException);

                plugin.getLogger().severe(
                        "Could not close database connection after "
                                + "initialization failure: "
                                + closeException.getMessage()
                );
            }
        }

        throw exception;
    }
}
