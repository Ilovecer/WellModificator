package im.com.wellmodificator;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.permissions.PermissionAttachment;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

final class ActiveModifierService implements Listener {

    private final WellModificator plugin;
    private final ModifierRegistry registry;
    private final SqlModifierStorage storage;
    private final Map<UUID, PermissionAttachment> attachments = new HashMap<UUID, PermissionAttachment>();

    ActiveModifierService(WellModificator plugin, ModifierRegistry registry) {
        this.plugin = plugin;
        this.registry = registry;
        this.storage = new SqlModifierStorage(plugin);
    }

    void load() {
        storage.open();
    }

    void close() {
        storage.close();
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
        storage.setModifier(player.getUniqueId(), player.getName(), definition.getId(), expiresAt);
        refreshPermissions(player);
        return statusFrom(expiresAt, System.currentTimeMillis());
    }

    ModifierStatus set(OfflinePlayer player, ModifierDefinition definition, long durationMillis) {
        long expiresAt = expiresAt(durationMillis);
        storage.setModifier(player.getUniqueId(), player.getName(), definition.getId(), expiresAt);

        Player online = player.getPlayer();
        if (online != null) {
            refreshPermissions(online);
        }
        return statusFrom(expiresAt, System.currentTimeMillis());
    }

    void clear(OfflinePlayer player, ModifierDefinition definition) {
        storage.deleteModifier(player.getUniqueId(), definition.getId());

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
        long now = System.currentTimeMillis();
        Set<UUID> changedPlayers = storage.deleteExpired(now);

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
        long expiresAt = storage.getExpiresAt(uuid, modifierId);
        if (removeExpired && expiresAt > 0L && expiresAt <= now) {
            storage.deleteModifier(uuid, modifierId);

            Player player = Bukkit.getPlayer(uuid);
            if (player != null) {
                refreshPermissions(player);
            }
            return 0L;
        }
        return expiresAt;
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
}
