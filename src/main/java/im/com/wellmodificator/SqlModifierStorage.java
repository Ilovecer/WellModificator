package im.com.wellmodificator;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

public final class SqlModifierStorage {

    private final WellModificator plugin;
    private final File databaseFile;
    private Connection connection;

    public SqlModifierStorage(WellModificator plugin) {
        this.plugin = plugin;
        this.databaseFile = new File(plugin.getDataFolder(), "data.db");
    }

    public void open() {
        try {
            if (connection != null && !connection.isClosed()) {
                return;
            }

            if (!plugin.getDataFolder().exists()) {
                plugin.getDataFolder().mkdirs();
            }

            Class.forName("org.sqlite.JDBC");
            connection = DriverManager.getConnection("jdbc:sqlite:" + databaseFile.getAbsolutePath());
            createTables();
            migrateLegacyYaml();
        } catch (ClassNotFoundException exception) {
            throw new IllegalStateException("SQLite driver was not found on the server classpath.", exception);
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not open SQLite database.", exception);
        }
    }

    public void close() {
        if (connection == null) {
            return;
        }

        try {
            connection.close();
        } catch (SQLException exception) {
            plugin.getLogger().warning("Could not close data.db: " + exception.getMessage());
        } finally {
            connection = null;
        }
    }

    public long getExpiresAt(UUID playerId, String modifierId) {
        String sql = "SELECT expires_at FROM player_modifiers WHERE player_uuid = ? AND modifier_id = ? LIMIT 1";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, playerId.toString());
            statement.setString(2, modifierId);
            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) {
                    return result.getLong("expires_at");
                }
            }
        } catch (SQLException exception) {
            plugin.getLogger().warning("Could not get modifier expires_at: " + exception.getMessage());
        }
        return 0L;
    }

    public Map<String, Long> getAllModifiers(UUID playerId) {
        Map<String, Long> modifiers = new HashMap<>();
        String sql = "SELECT modifier_id, expires_at FROM player_modifiers WHERE player_uuid = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, playerId.toString());
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    modifiers.put(result.getString("modifier_id"), result.getLong("expires_at"));
                }
            }
        } catch (SQLException exception) {
            plugin.getLogger().warning("Could not get all modifiers: " + exception.getMessage());
        }
        return modifiers;
    }

    public void setModifier(UUID playerId, String playerName, String modifierId, long expiresAt) {
        savePlayer(playerId, playerName);
        String sql = "INSERT OR REPLACE INTO player_modifiers(player_uuid, modifier_id, expires_at) VALUES(?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, playerId.toString());
            statement.setString(2, modifierId);
            statement.setLong(3, expiresAt);
            statement.executeUpdate();
        } catch (SQLException exception) {
            plugin.getLogger().warning("Could not set modifier: " + exception.getMessage());
        }
    }

    public void deleteModifier(UUID playerId, String modifierId) {
        String sql = "DELETE FROM player_modifiers WHERE player_uuid = ? AND modifier_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, playerId.toString());
            statement.setString(2, modifierId);
            statement.executeUpdate();
        } catch (SQLException exception) {
            plugin.getLogger().warning("Could not delete modifier: " + exception.getMessage());
        }
    }

    public Set<UUID> deleteExpired(long now) {
        Set<UUID> affectedPlayers = new HashSet<>();
        String selectSql = "SELECT DISTINCT player_uuid FROM player_modifiers WHERE expires_at > 0 AND expires_at <= ?";
        try (PreparedStatement statement = connection.prepareStatement(selectSql)) {
            statement.setLong(1, now);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    affectedPlayers.add(UUID.fromString(result.getString("player_uuid")));
                }
            }
        } catch (SQLException exception) {
            plugin.getLogger().warning("Could not find expired modifiers: " + exception.getMessage());
        }

        if (!affectedPlayers.isEmpty()) {
            String deleteSql = "DELETE FROM player_modifiers WHERE expires_at > 0 AND expires_at <= ?";
            try (PreparedStatement statement = connection.prepareStatement(deleteSql)) {
                statement.setLong(1, now);
                statement.executeUpdate();
            } catch (SQLException exception) {
                plugin.getLogger().warning("Could not delete expired modifiers: " + exception.getMessage());
            }
        }
        
        return affectedPlayers;
    }

    private void savePlayer(UUID playerId, String playerName) {
        String insertSql = "INSERT OR IGNORE INTO players(uuid, name) VALUES(?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(insertSql)) {
            statement.setString(1, playerId.toString());
            statement.setString(2, playerName == null ? "Unknown" : playerName);
            statement.executeUpdate();
        } catch (SQLException exception) {
            plugin.getLogger().warning("Could not save player: " + exception.getMessage());
        }

        if (playerName != null) {
            String updateSql = "UPDATE players SET name = ? WHERE uuid = ?";
            try (PreparedStatement statement = connection.prepareStatement(updateSql)) {
                statement.setString(1, playerName);
                statement.setString(2, playerId.toString());
                statement.executeUpdate();
            } catch (SQLException exception) {
                plugin.getLogger().warning("Could not update player name: " + exception.getMessage());
            }
        }
    }

    private void createTables() throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA journal_mode = WAL");
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS players ("
                    + "uuid TEXT PRIMARY KEY,"
                    + "name TEXT NOT NULL"
                    + ")");
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS player_modifiers ("
                    + "player_uuid TEXT NOT NULL,"
                    + "modifier_id TEXT NOT NULL,"
                    + "expires_at INTEGER NOT NULL,"
                    + "PRIMARY KEY(player_uuid, modifier_id)"
                    + ")");
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS idx_player_modifiers_player ON player_modifiers(player_uuid)");
        }
    }

    private void migrateLegacyYaml() {
        File legacyFile = new File(plugin.getDataFolder(), "data.yml");
        if (!legacyFile.exists()) {
            return;
        }

        YamlConfiguration legacy = YamlConfiguration.loadConfiguration(legacyFile);
        ConfigurationSection players = legacy.getConfigurationSection("players");
        if (players == null) {
            renameLegacyFile(legacyFile);
            return;
        }

        int migratedPlayers = 0;
        for (String rawUuid : players.getKeys(false)) {
            UUID playerId;
            try {
                playerId = UUID.fromString(rawUuid);
            } catch (IllegalArgumentException ignored) {
                continue;
            }

            String name = players.getString(rawUuid + ".name", "Unknown");
            savePlayer(playerId, name);

            ConfigurationSection modifiers = players.getConfigurationSection(rawUuid + ".modifiers");
            if (modifiers != null) {
                for (String modifierId : modifiers.getKeys(false)) {
                    long expiresAt = modifiers.getLong(modifierId, 0L);
                    setModifier(playerId, name, modifierId, expiresAt);
                }
            }

            migratedPlayers++;
        }

        if (migratedPlayers > 0) {
            plugin.getLogger().info("Migrated " + migratedPlayers + " players from data.yml to data.db.");
        }
        renameLegacyFile(legacyFile);
    }

    private void renameLegacyFile(File legacyFile) {
        File migratedFile = new File(plugin.getDataFolder(), "data.yml.migrated");
        if (!legacyFile.renameTo(migratedFile)) {
            plugin.getLogger().warning("Could not rename legacy data.yml after SQLite migration.");
        }
    }
}
