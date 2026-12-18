package com.bloodmoon.police;

import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.*;
import java.time.Instant;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;

public final class DatabaseManager implements AutoCloseable {

    private static final int DATABASE_VERSION = 2;

    private final JavaPlugin plugin;
    private final Path databasePath;
    private Connection connection;

    // Constructor এখানে থাকবে
