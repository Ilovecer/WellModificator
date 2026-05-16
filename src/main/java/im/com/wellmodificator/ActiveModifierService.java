package im.com.wellmodificator;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.permissions.PermissionAttachment;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

final class ActiveModifierService implements Listener {

    private static final String DATA_FILE_NAME = "data.yml";
    private static final String PLAYERS_SECTION = "players";
    private static final String MODIFIERS_SECTION = "modifiers";

    private final WellModificator plugin;
    private final ModifierRegistry registry;
    private final Map<UUID, PermissionAttachment> attachments = new HashMap<UUID, PermissionAttachment>();

    private File dataFile;
    private YamlConfiguration data;

    ActiveModifierService(WellModificator plugin, ModifierRegistry registry) {
        this.plugin = plugin;
        this.registry = registry;
    }

    void load() {
        dataFile = new File(plugin.getDataFolder(), DATA_FILE_NAME);
        ensureDataFile();
        data = YamlConfiguration.loadConfiguration(dataFile);
    }

    void save() {
        if (data == null || dataFile == null) {
            return;
        }

        try {
            data.save(dataFile);
        } catch (IOException ex) {
            plugin.getLogger().warning("Cannot save " + DATA_FILE_NAME + ": " + ex.getMessage());
        }
    }

    ModifierStatus getStatus(Player player, ModifierDefinition definition) {
        long now = System.currentTimeMillis();
        ModifierStatus storedStatus = statusFrom(readStoredExpiresAt(player.getUniqueId(), definition.getId(), true, now), now);
        if (storedStatus.isActive()) {
            return storedStatus;
        }

        if (externalPermissionsCountAsForever() && hasAllPermissions(player, definition)) {
            return ModifierStatus.forever();
        }
        return ModifierStatus.inactive();
    }

    ModifierStatus getStoredStatus(OfflinePlayer player, ModifierDefinition definition) {
        long now = System.currentTimeMillis();
        return statusFrom(readStoredExpiresAt(player.getUniqueId(), definition.getId(), true, now), now);
    }

    ModifierStatus activate(Player player, ModifierDefinition definition) {
        ModifierStatus current = getStatus(player, definition);
        if (current.isForever()) {
            return current;
        }

        long expiresAt = expiresAt(definition.getDurationMillis());
        writeStoredModifier(player.getUniqueId(), player.getName(), definition.getId(), expiresAt);
        save();
        refreshPermissions(player);
        return statusFrom(expiresAt, System.currentTimeMillis());
    }

    ModifierStatus set(OfflinePlayer player, ModifierDefinition definition, long durationMillis) {
        long expiresAt = expiresAt(durationMillis);
        writeStoredModifier(player.getUniqueId(), player.getName(), definition.getId(), expiresAt);
        save();

        Player online = player.getPlayer();
        if (online != null) {
            refreshPermissions(online);
        }
        return statusFrom(expiresAt, System.currentTimeMillis());
    }

    void clear(OfflinePlayer player, ModifierDefinition definition) {
        requireData();
        data.set(playerPath(player.getUniqueId()) + "." + MODIFIERS_SECTION + "." + definition.getId(), null);
        save();

        Player online = player.getPlayer();
        if (online != null) {
            refreshPermissions(online);
        }
    }

    void refreshPermissions(Player player) {
        removeAttachment(player.getUniqueId());

        Set<String> permissions = activePermissionNodes(player.getUniqueId(), System.currentTimeMillis());
        if (permissions.isEmpty()) {
            return;
        }

        PermissionAttachment attachment = player.addAttachment(plugin);
        for (String permission : permissions) {
            attachment.setPermission(permission, true);
        }

        attachments.put(player.getUniqueId(), attachment);
        player.recalculatePermissions();
    }

    void cleanupExpired() {
        requireData();
        ConfigurationSection players = data.getConfigurationSection(PLAYERS_SECTION);
        if (players == null) {
            return;
        }

        long now = System.currentTimeMillis();
        boolean changedData = false;
        Set<UUID> changedPlayers = new HashSet<UUID>();

        for (String uuidText : players.getKeys(false)) {
            UUID uuid = parseUuid(uuidText);
            if (uuid == null) {
                continue;
            }

            ConfigurationSection modifiers = players.getConfigurationSection(uuidText + "." + MODIFIERS_SECTION);
            if (modifiers == null) {
                continue;
            }

            for (String modifierId : new HashSet<String>(modifiers.getKeys(false))) {
                long expiresAt = modifiers.getLong(modifierId, 0L);
                if (expiresAt > 0L && expiresAt <= now) {
                    modifiers.set(modifierId, null);
                    changedData = true;
                    changedPlayers.add(uuid);
                }
            }
        }

        if (!changedData) {
            return;
        }

        save();
        for (UUID uuid : changedPlayers) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) {
                refreshPermissions(player);
            }
        }
    }

    void clearAttachments() {
        for (UUID uuid : new HashSet<UUID>(attachments.keySet())) {
            removeAttachment(uuid);
        }
        attachments.clear();
    }

    @EventHandler
    private void onJoin(PlayerJoinEvent event) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> refreshPermissions(event.getPlayer()), 1L);
    }

    @EventHandler
    private void onQuit(PlayerQuitEvent event) {
        removeAttachment(event.getPlayer().getUniqueId());
    }

    private Set<String> activePermissionNodes(UUID uuid, long now) {
        Set<String> permissions = new LinkedHashSet<String>();
        for (ModifierDefinition definition : registry.all()) {
            long expiresAt = readStoredExpiresAt(uuid, definition.getId(), false, now);
            if (expiresAt == ModifierDefinition.FOREVER || expiresAt > now) {
                permissions.addAll(definition.getPermissions());
            }
        }
        return permissions;
    }

    private long readStoredExpiresAt(UUID uuid, String modifierId, boolean removeExpired, long now) {
        requireData();
        String path = playerPath(uuid) + "." + MODIFIERS_SECTION + "." + modifierId;
        long expiresAt = data.getLong(path, 0L);
        if (removeExpired && expiresAt > 0L && expiresAt <= now) {
            data.set(path, null);
            save();

            Player player = Bukkit.getPlayer(uuid);
            if (player != null) {
                refreshPermissions(player);
            }
            return 0L;
        }
        return expiresAt;
    }

    private void writeStoredModifier(UUID uuid, String name, String modifierId, long expiresAt) {
        requireData();
        String root = playerPath(uuid);
        data.set(root + ".name", name);
        data.set(root + "." + MODIFIERS_SECTION + "." + modifierId, expiresAt);
    }

    private ModifierStatus statusFrom(long expiresAt, long now) {
        if (expiresAt == ModifierDefinition.FOREVER) {
            return ModifierStatus.forever();
        }
        if (expiresAt > now) {
            return ModifierStatus.until(expiresAt);
        }
        return ModifierStatus.inactive();
    }

    private long expiresAt(long durationMillis) {
        if (durationMillis == ModifierDefinition.FOREVER) {
            return ModifierDefinition.FOREVER;
        }
        return System.currentTimeMillis() + Math.max(1L, durationMillis);
    }

    private boolean externalPermissionsCountAsForever() {
        return plugin.getConfig().getBoolean("settings.external-permission-is-forever", true);
    }

    private boolean hasAllPermissions(Player player, ModifierDefinition definition) {
        if (definition.getPermissions().isEmpty()) {
            return false;
        }

        for (String permission : definition.getPermissions()) {
            if (!player.hasPermission(permission)) {
                return false;
            }
        }
        return true;
    }

    private UUID parseUuid(String raw) {
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private void removeAttachment(UUID uuid) {
        PermissionAttachment attachment = attachments.remove(uuid);
        Player player = Bukkit.getPlayer(uuid);
        if (attachment == null || player == null) {
            return;
        }

        try {
            player.removeAttachment(attachment);
            player.recalculatePermissions();
        } catch (IllegalArgumentException ignored) {
        }
    }

    private void ensureDataFile() {
        if (dataFile.exists()) {
            return;
        }

        try {
            plugin.getDataFolder().mkdirs();
            if (!dataFile.createNewFile()) {
                plugin.getLogger().warning(DATA_FILE_NAME + " was not created.");
            }
        } catch (IOException ex) {
            plugin.getLogger().warning("Cannot create " + DATA_FILE_NAME + ": " + ex.getMessage());
        }
    }

    private void requireData() {
        if (data == null) {
            load();
        }
    }

    private String playerPath(UUID uuid) {
        return PLAYERS_SECTION + "." + uuid.toString();
    }
}
