package me.Fupery.ArtMap.IO.Database;

import java.io.File;
import java.io.IOException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.concurrent.locks.ReentrantLock;
import java.util.logging.Level;

import org.bukkit.Bukkit;

import me.Fupery.ArtMap.ArtMap;

public class SQLiteDatabase {
    protected final File dbFile;
    private Connection connection;
    private ReentrantLock connectionLock = new ReentrantLock(true);
    private volatile boolean closed = false;

    public SQLiteDatabase(File dbFile) {
        this.dbFile = dbFile;
    }

    private void logSevere(String msg, Throwable t) {
        ArtMap plugin = ArtMap.instance();
        if (plugin != null) {
            plugin.getLogger().log(Level.SEVERE, msg, t);
        } else {
            Bukkit.getLogger().log(Level.SEVERE, "[ArtMap] " + msg, t);
        }
    }

    protected Connection getConnection() {
        if (closed) {
            return null;
        }
        if (!dbFile.exists()) {
            try {
                if (!dbFile.createNewFile()) {
                    Bukkit.getLogger().warning(String.format("[ArtMap] Could not create '%s'!", dbFile.getAbsolutePath()));
                    return null;
                }
            } catch (IOException e) {
                logSevere(String.format("File write error: '%s'!", dbFile.getAbsolutePath()), e);
                return null;
            }
        }
        try {
            if (connection != null && !connection.isClosed()) {
                return connection;
            }
            Class.forName("org.sqlite.JDBC");
            connection = DriverManager.getConnection("jdbc:sqlite:" + dbFile + "?busy_timeout=5000");
        } catch (SQLException | ClassNotFoundException e) {
            connection = null;
            logSevere(String.format("File write error: '%s'!", dbFile.getAbsolutePath()), e);
        }
        return connection;
    }

    public void close() {
        connectionLock.lock();
        try {
            closed = true;
            if (connection != null && !connection.isClosed()) {
                connection.close();
            }
            connection = null;
        } catch (SQLException e) {
            logSevere("Error closing ArtMap SQLite connection.", e);
        } finally {
            connectionLock.unlock();
        }
    }

    protected void initialize(SQLiteTable... tables) throws SQLException {
        connection = getConnection();
        for (SQLiteTable table : tables) {
            table.create();
        }
    }

    public ReentrantLock getLock() {
        return connectionLock;
    }
}
