package im.com.wellmodificator;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class ConfirmMenuService {

    private static final String TITLE_PATH = "menu.title";
    private static final String SIZE_PATH = "menu.size";
    private static final String MODIFIER_SLOT_PATH = "menu.modifier-slot";
    private static final String CONFIRM_SLOTS_PATH = "menu.confirm-slots";
    private static final String CANCEL_SLOTS_PATH = "menu.cancel-slots";
    private static final String FILLER_SLOTS_PATH = "menu.filler-slots";
    private static final String DEFAULT_TITLE = "\u041F\u043E\u0434\u0442\u0432\u0435\u0440\u0436\u0434\u0435\u043D\u0438\u0435";

    private final WellModificator plugin;
    private final TextFormatter formatter;
    private final ModifierRegistry registry;
    private final ModifierItemService itemService;
    private final ActiveModifierService activeModifiers;

    ConfirmMenuService(WellModificator plugin, TextFormatter formatter, ModifierRegistry registry,
                       ModifierItemService itemService, ActiveModifierService activeModifiers) {
        this.plugin = plugin;
        this.formatter = formatter;
        this.registry = registry;
        this.itemService = itemService;
        this.activeModifiers = activeModifiers;
    }

    void open(Player player, ModifierDefinition definition) {
        ConfirmMenuHolder holder = new ConfirmMenuHolder(definition.getId());
        String title = formatter.toLegacy(plugin.getConfig().getString(TITLE_PATH, DEFAULT_TITLE));
        Inventory inventory = Bukkit.createInventory(holder, menuSize(), title);

        holder.setInventory(inventory);
        render(player, inventory, holder);
        player.openInventory(inventory);
    }

    boolean isConfirmSlot(int slot) {
        return slotsFromConfig(CONFIRM_SLOTS_PATH).contains(slot);
    }

    boolean isCancelSlot(int slot) {
        return slotsFromConfig(CANCEL_SLOTS_PATH).contains(slot);
    }

    void refreshOpenMenus() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            Inventory inventory = player.getOpenInventory().getTopInventory();
            if (inventory.getHolder() instanceof ConfirmMenuHolder) {
                render(player, inventory, (ConfirmMenuHolder) inventory.getHolder());
            }
        }
    }

    private void render(Player player, Inventory inventory, ConfirmMenuHolder holder) {
        ModifierDefinition definition = registry.find(holder.getModifierId());
        if (definition == null) {
            player.closeInventory();
            return;
        }

        ModifierStatus status = activeModifiers.getStatus(player, definition);
        Map<String, String> placeholders = placeholders(player, definition, status);

        paintSlots(inventory, fillerSlots(), menuItem("menu.items.filler", placeholders));
        paintSlots(inventory, slotsFromConfig(CONFIRM_SLOTS_PATH),
                menuItem(status.isActive() ? "menu.items.active-confirm" : "menu.items.confirm", placeholders));
        paintSlots(inventory, slotsFromConfig(CANCEL_SLOTS_PATH), menuItem("menu.items.cancel", placeholders));

        int modifierSlot = plugin.getConfig().getInt(MODIFIER_SLOT_PATH, 22);
        if (isInsideMenu(modifierSlot, inventory)) {
            inventory.setItem(modifierSlot, itemService.createPreviewItem(definition));
        }
    }

    private ItemStack menuItem(String path, Map<String, String> placeholders) {
        ConfigurationSection section = plugin.getConfig().getConfigurationSection(path);
        Material material = Material.GRAY_STAINED_GLASS_PANE;
        String name = "";
        List<String> lore = Collections.emptyList();

        if (section != null) {
            material = readMaterial(section.getString("material", material.name()));
            name = section.getString("name", "");
            lore = section.getStringList("lore");
        }

        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return item;
        }

        meta.setDisplayName(formatter.toLegacy(name, placeholders));
        meta.setLore(coloredLore(lore, placeholders));
        item.setItemMeta(meta);
        return item;
    }

    private List<String> coloredLore(List<String> lore, Map<String, String> placeholders) {
        List<String> colored = new ArrayList<String>(lore.size());
        for (String line : lore) {
            colored.add(formatter.toLegacy(line, placeholders));
        }
        return colored;
    }

    private Map<String, String> placeholders(Player player, ModifierDefinition definition, ModifierStatus status) {
        Map<String, String> placeholders = new HashMap<String, String>();
        placeholders.put("{player}", player.getName());
        placeholders.put("{modifier_id}", definition.getId());
        placeholders.put("{modifier}", formatter.strip(formatter.toLegacy(definition.getName())));
        placeholders.put("{remaining}", status.formatRemaining());
        return placeholders;
    }

    private void paintSlots(Inventory inventory, Set<Integer> slots, ItemStack item) {
        for (Integer slot : slots) {
            if (slot != null && isInsideMenu(slot, inventory)) {
                inventory.setItem(slot, item.clone());
            }
        }
    }

    private boolean isInsideMenu(int slot, Inventory inventory) {
        return slot >= 0 && slot < inventory.getSize();
    }

    private Material readMaterial(String raw) {
        Material material = Material.matchMaterial(raw == null ? "" : raw.toUpperCase(Locale.ROOT));
        return material == null ? Material.GRAY_STAINED_GLASS_PANE : material;
    }

    private Set<Integer> fillerSlots() {
        List<Integer> configured = plugin.getConfig().getIntegerList(FILLER_SLOTS_PATH);
        if (!configured.isEmpty()) {
            return new HashSet<Integer>(configured);
        }

        Set<Integer> slots = new HashSet<Integer>();
        for (int slot = 0; slot < menuSize(); slot++) {
            slots.add(slot);
        }
        slots.removeAll(slotsFromConfig(CONFIRM_SLOTS_PATH));
        slots.removeAll(slotsFromConfig(CANCEL_SLOTS_PATH));
        slots.remove(plugin.getConfig().getInt(MODIFIER_SLOT_PATH, 22));
        return slots;
    }

    private Set<Integer> slotsFromConfig(String path) {
        return new HashSet<Integer>(plugin.getConfig().getIntegerList(path));
    }

    private int menuSize() {
        int size = plugin.getConfig().getInt(SIZE_PATH, 45);
        int clamped = Math.max(9, Math.min(54, size));
        return (clamped / 9) * 9;
    }
}
