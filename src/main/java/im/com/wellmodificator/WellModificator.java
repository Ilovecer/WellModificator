package im.com.wellmodificator;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.Collections;
import java.util.List;
import java.util.Map;

public final class WellModificator extends JavaPlugin {

    private static final String MAIN_COMMAND = "wellmodificator";
    private static final long TICKS_PER_SECOND = 20L;

    private TextFormatter formatter;
    private ModifierRegistry registry;
    private ModifierItemService itemService;
    private ActiveModifierService activeModifiers;
    private ConfirmMenuService confirmMenu;
    private BukkitTask cleanupTask;
    private BukkitTask menuUpdateTask;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        formatter = new TextFormatter(getLogger());
        registry = new ModifierRegistry(this);
        itemService = new ModifierItemService(this, formatter, registry);
        activeModifiers = new ActiveModifierService(this, registry);
        confirmMenu = new ConfirmMenuService(this, formatter, registry, itemService, activeModifiers);

        registry.reload();
        activeModifiers.load();
        registerListeners();
        registerCommand();
        startTasks();
        refreshOnlinePermissions();
    }

    @Override
    public void onDisable() {
        stopTask(cleanupTask);
        stopTask(menuUpdateTask);

        if (activeModifiers != null) {
            activeModifiers.close();
            activeModifiers.clearAttachments();
        }
    }

    void reloadPlugin() {
        reloadConfig();
        registry.reload();
        activeModifiers.load();
        refreshOnlinePermissions();
        startTasks();
    }

    TextFormatter getTextFormatter() {
        return formatter;
    }

    boolean consumeInCreative() {
        return getConfig().getBoolean("settings.consume-in-creative", true);
    }

    void sendMessage(CommandSender sender, String path) {
        sendMessage(sender, path, Collections.emptyMap());
    }

    void sendMessage(CommandSender sender, String path, Map<String, String> placeholders) {
        String configPath = "messages." + path;
        Object value = getConfig().get(configPath);

        if (value instanceof List) {
            for (String line : getConfig().getStringList(configPath)) {
                formatter.send(sender, line, placeholders);
            }
            return;
        }

        String message = getConfig().getString(configPath, "");
        if (!message.isEmpty()) {
            formatter.send(sender, message, placeholders);
        }
    }

    private void registerListeners() {
        ModifierListener listener = new ModifierListener(this, registry, itemService, activeModifiers, confirmMenu);
        getServer().getPluginManager().registerEvents(listener, this);
        getServer().getPluginManager().registerEvents(activeModifiers, this);
    }

    private void registerCommand() {
        PluginCommand command = getCommand(MAIN_COMMAND);
        if (command == null) {
            getLogger().warning("Command /" + MAIN_COMMAND + " is missing from plugin.yml.");
            return;
        }

        WellModificatorCommand executor = new WellModificatorCommand(this, registry, itemService, activeModifiers);
        command.setExecutor(executor);
        command.setTabCompleter(executor);
    }

    private void startTasks() {
        stopTask(cleanupTask);
        stopTask(menuUpdateTask);

        long cleanupPeriod = Math.max(1L, getConfig().getLong("settings.cleanup-interval-seconds", 5L)) * TICKS_PER_SECOND;
        cleanupTask = Bukkit.getScheduler().runTaskTimer(this, () -> activeModifiers.cleanupExpired(), cleanupPeriod, cleanupPeriod);
        menuUpdateTask = Bukkit.getScheduler().runTaskTimer(this, () -> confirmMenu.refreshOpenMenus(), TICKS_PER_SECOND, TICKS_PER_SECOND);
    }

    private void refreshOnlinePermissions() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            activeModifiers.refreshPermissions(player);
        }
    }

    private void stopTask(BukkitTask task) {
        if (task != null) {
            task.cancel();
        }
    }
}
