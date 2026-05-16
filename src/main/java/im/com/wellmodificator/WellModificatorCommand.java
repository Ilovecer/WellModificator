package im.com.wellmodificator;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class WellModificatorCommand implements CommandExecutor, TabCompleter {

    private static final String ADMIN_PERMISSION = "wellmodificator.admin";
    private static final List<String> SUB_COMMANDS = Arrays.asList("give", "set", "clear", "status", "list", "reload");
    private static final List<String> PLAYER_COMMANDS = Arrays.asList("give", "set", "clear", "status");
    private static final List<String> MODIFIER_COMMANDS = Arrays.asList("give", "set", "clear", "status");
    private static final List<String> DURATION_HINTS = Arrays.asList("1h", "3h", "6h", "3d", "forever");

    private final WellModificator plugin;
    private final ModifierRegistry registry;
    private final ModifierItemService itemService;
    private final ActiveModifierService activeModifiers;

    WellModificatorCommand(WellModificator plugin, ModifierRegistry registry,
                           ModifierItemService itemService, ActiveModifierService activeModifiers) {
        this.plugin = plugin;
        this.registry = registry;
        this.itemService = itemService;
        this.activeModifiers = activeModifiers;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(ADMIN_PERMISSION)) {
            plugin.sendMessage(sender, "no-permission");
            return true;
        }

        if (args.length == 0) {
            sendUsage(sender);
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "reload":
                plugin.reloadPlugin();
                plugin.sendMessage(sender, "reloaded");
                break;
            case "list":
                sendModifierList(sender);
                break;
            case "give":
                handleGive(sender, args);
                break;
            case "status":
                handleStatus(sender, args);
                break;
            case "clear":
                handleClear(sender, args);
                break;
            case "set":
                handleSet(sender, args);
                break;
            default:
                sendUsage(sender);
                break;
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission(ADMIN_PERMISSION)) {
            return Collections.emptyList();
        }
        if (args.length == 1) {
            return filter(args[0], SUB_COMMANDS);
        }
        if (args.length == 2 && isPlayerSubCommand(args[0])) {
            return filter(args[1], onlinePlayerNames());
        }
        if (args.length == 3 && isModifierSubCommand(args[0])) {
            return filter(args[2], registry.ids());
        }
        if (args.length == 4 && args[0].equalsIgnoreCase("set")) {
            return filter(args[3], DURATION_HINTS);
        }
        return Collections.emptyList();
    }

    private void handleGive(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sendUsage(sender);
            return;
        }

        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            plugin.sendMessage(sender, "player-not-found");
            return;
        }

        ModifierDefinition definition = findModifier(sender, args[2]);
        if (definition == null) {
            return;
        }

        int amount = args.length >= 4 ? parseAmount(args[3]) : 1;
        itemService.give(target, definition, amount);

        Map<String, String> placeholders = placeholders(target, definition);
        placeholders.put("{amount}", String.valueOf(amount));
        plugin.sendMessage(sender, "item-given", placeholders);
    }

    private void handleStatus(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sendUsage(sender);
            return;
        }

        ModifierDefinition definition = findModifier(sender, args[2]);
        if (definition == null) {
            return;
        }

        OfflinePlayer target = Bukkit.getOfflinePlayer(args[1]);
        Player online = target.getPlayer();
        ModifierStatus status = online == null
                ? activeModifiers.getStoredStatus(target, definition)
                : activeModifiers.getStatus(online, definition);
        Map<String, String> placeholders = placeholders(target, definition);
        placeholders.put("{remaining}", status.formatRemaining());
        plugin.sendMessage(sender, status.isActive() ? "status-active" : "status-inactive", placeholders);
    }

    private void handleClear(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sendUsage(sender);
            return;
        }

        ModifierDefinition definition = findModifier(sender, args[2]);
        if (definition == null) {
            return;
        }

        OfflinePlayer target = Bukkit.getOfflinePlayer(args[1]);
        activeModifiers.clear(target, definition);
        plugin.sendMessage(sender, "cleared", placeholders(target, definition));
    }

    private void handleSet(CommandSender sender, String[] args) {
        if (args.length < 4) {
            sendUsage(sender);
            return;
        }

        ModifierDefinition definition = findModifier(sender, args[2]);
        if (definition == null) {
            return;
        }

        OfflinePlayer target = Bukkit.getOfflinePlayer(args[1]);
        long durationMillis = registry.parseDuration(args[3]);
        ModifierStatus status = activeModifiers.set(target, definition, durationMillis);

        Map<String, String> placeholders = placeholders(target, definition);
        placeholders.put("{remaining}", status.formatRemaining());
        plugin.sendMessage(sender, "set", placeholders);
    }

    private ModifierDefinition findModifier(CommandSender sender, String id) {
        ModifierDefinition definition = registry.find(id);
        if (definition != null) {
            return definition;
        }
        Map<String, String> placeholders = new HashMap<String, String>();
        placeholders.put("{modifier}", id);
        plugin.sendMessage(sender, "modifier-not-found", placeholders);
        return null;
    }

    private int parseAmount(String raw) {
        try {
            return Math.max(1, Integer.parseInt(raw));
        } catch (NumberFormatException ignored) {
            return 1;
        }
    }

    private Map<String, String> placeholders(OfflinePlayer player, ModifierDefinition definition) {
        Map<String, String> placeholders = new HashMap<String, String>();
        placeholders.put("{player}", player.getName() == null ? player.getUniqueId().toString() : player.getName());
        placeholders.put("{modifier}", plugin.getTextFormatter().strip(plugin.getTextFormatter().toLegacy(definition.getName())));
        placeholders.put("{modifier_id}", definition.getId());
        return placeholders;
    }

    private boolean isPlayerSubCommand(String value) {
        return PLAYER_COMMANDS.contains(value.toLowerCase(Locale.ROOT));
    }

    private boolean isModifierSubCommand(String value) {
        return MODIFIER_COMMANDS.contains(value.toLowerCase(Locale.ROOT));
    }

    private List<String> filter(String prefix, List<String> values) {
        String lower = prefix.toLowerCase(Locale.ROOT);
        List<String> result = new ArrayList<String>();
        for (String value : values) {
            if (value.toLowerCase(Locale.ROOT).startsWith(lower)) {
                result.add(value);
            }
        }
        return result;
    }

    private List<String> onlinePlayerNames() {
        List<String> result = new ArrayList<String>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            result.add(player.getName());
        }
        return result;
    }

    private void sendModifierList(CommandSender sender) {
        Map<String, String> placeholders = new HashMap<String, String>();
        placeholders.put("{modifiers}", String.join(", ", registry.ids()));
        plugin.sendMessage(sender, "list", placeholders);
    }

    private void sendUsage(CommandSender sender) {
        plugin.sendMessage(sender, "usage");
    }
}
