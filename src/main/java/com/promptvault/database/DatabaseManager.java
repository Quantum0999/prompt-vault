package com.promptvault.database;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/**
 * Opens connections to the local SQLite database, creates the tables on first launch,
 * and offers small helpers for running PreparedStatements. Also stores app settings (such as the theme).
 */
public class DatabaseManager {

    private final Path databasePath;

    public DatabaseManager(Path databasePath) {
        this.databasePath = databasePath;
    }

    /**
     * Uses the standard per-user data folder of each operating system:
     * macOS ~/Library/Application Support/PromptVault, Windows %APPDATA%\PromptVault,
     * Linux ~/.local/share/promptvault.
     */
    public static DatabaseManager createDefault() {
        String os = System.getProperty("os.name").toLowerCase();
        String home = System.getProperty("user.home");
        Path folder;
        if (os.contains("mac")) {
            folder = Path.of(home, "Library", "Application Support", "PromptVault");
        } else if (os.contains("win")) {
            String appData = System.getenv("APPDATA");
            folder = appData == null || appData.isBlank()
                    ? Path.of(home, "AppData", "Roaming", "PromptVault") : Path.of(appData, "PromptVault");
        } else {
            folder = Path.of(home, ".local", "share", "promptvault");
        }
        return new DatabaseManager(folder.resolve("promptvault.db"));
    }

    public Path getDatabasePath() {
        return databasePath;
    }

    /** Creates the data folder and all tables if they do not exist yet. */
    public void initialise() throws SQLException {
        try {
            Files.createDirectories(databasePath.toAbsolutePath().getParent());
        } catch (IOException e) {
            throw new SQLException("Could not create the data folder: " + e.getMessage(), e);
        }

        try (Connection connection = getConnection();
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS prompts (
                        id          INTEGER PRIMARY KEY AUTOINCREMENT,
                        title       TEXT    NOT NULL,
                        description TEXT    NOT NULL DEFAULT '',
                        content     TEXT    NOT NULL,
                        category    TEXT    NOT NULL DEFAULT 'General',
                        tags        TEXT    NOT NULL DEFAULT '',
                        favourite   INTEGER NOT NULL DEFAULT 0,
                        is_example  INTEGER NOT NULL DEFAULT 0,
                        created_at  TEXT    NOT NULL,
                        updated_at  TEXT    NOT NULL
                    )""");
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS prompt_versions (
                        id             INTEGER PRIMARY KEY AUTOINCREMENT,
                        prompt_id      INTEGER NOT NULL REFERENCES prompts(id) ON DELETE CASCADE,
                        version_number INTEGER NOT NULL,
                        content        TEXT    NOT NULL,
                        note           TEXT    NOT NULL DEFAULT '',
                        saved_at       TEXT    NOT NULL
                    )""");
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS idx_versions_prompt ON prompt_versions(prompt_id)");
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS settings (key TEXT PRIMARY KEY, value TEXT NOT NULL)");
            // One row per agent instruction file (CLAUDE.md, .cursorrules, ...) that Prompt Vault manages.
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS agent_installs (
                        id                INTEGER PRIMARY KEY AUTOINCREMENT,
                        project_folder    TEXT NOT NULL,
                        target            TEXT NOT NULL,
                        prompt_ids        TEXT NOT NULL,
                        installed_content TEXT NOT NULL,
                        installed_at      TEXT NOT NULL,
                        UNIQUE (project_folder, target)
                    )""");
        }
    }

    /**
     * Opens a new connection. Callers must close it, ideally with try-with-resources.
     * Foreign keys are switched on so that deleting a prompt also deletes its versions.
     */
    public Connection getConnection() throws SQLException {
        Connection connection = DriverManager.getConnection("jdbc:sqlite:" + databasePath.toAbsolutePath());
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys = ON");
        }
        return connection;
    }

    /** Creates a PreparedStatement and fills in its ? placeholders, in order. */
    public static PreparedStatement prepare(Connection connection, String sql, Object... values) throws SQLException {
        PreparedStatement statement = connection.prepareStatement(sql);
        for (int i = 0; i < values.length; i++) {
            statement.setObject(i + 1, values[i]);
        }
        return statement;
    }

    /** Runs an INSERT, UPDATE or DELETE and returns the number of rows changed. */
    public int update(String sql, Object... values) throws SQLException {
        try (Connection connection = getConnection();
             PreparedStatement statement = prepare(connection, sql, values)) {
            return statement.executeUpdate();
        }
    }

    /** Runs a query such as SELECT COUNT(*) and returns the number in its first column (0 if no row). */
    public int queryNumber(String sql, Object... values) throws SQLException {
        try (Connection connection = getConnection();
             PreparedStatement statement = prepare(connection, sql, values);
             ResultSet results = statement.executeQuery()) {
            return results.next() ? results.getInt(1) : 0;
        }
    }

    /** The current time, rounded to milliseconds so it is stored and read back exactly. */
    public static LocalDateTime now() {
        return LocalDateTime.now().truncatedTo(ChronoUnit.MILLIS);
    }

    /** Returns a stored setting, or the default value if it has never been saved. */
    public String getSetting(String key, String defaultValue) {
        try (Connection connection = getConnection();
             PreparedStatement statement = prepare(connection, "SELECT value FROM settings WHERE key = ?", key);
             ResultSet results = statement.executeQuery()) {
            return results.next() ? results.getString("value") : defaultValue;
        } catch (SQLException e) {
            System.err.println("Could not read setting '" + key + "': " + e.getMessage());
            return defaultValue;
        }
    }

    public void saveSetting(String key, String value) {
        try {
            update("INSERT INTO settings (key, value) VALUES (?, ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value",
                    key, value);
        } catch (SQLException e) {
            System.err.println("Could not save setting '" + key + "': " + e.getMessage());
        }
    }
}
