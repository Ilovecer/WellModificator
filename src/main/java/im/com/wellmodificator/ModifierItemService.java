package im.com.wellmodificator;

import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class ModifierItemService {

    private static final String MODIFIER_TAG = "modifier-id";

    private final WellModificator plugin;
    private final TextFormatter formatter;
    private final ModifierRegistry registry;
    private final NamespacedKey modifierKey;

    ModifierItemService(WellModificator plugin, TextFormatter formatter, ModifierRegistry registry) {
        this.plugin = plugin;
        this.formatter = formatter;
        this.registry = registry;
        this.modifierKey = new NamespacedKey(plugin, MODIFIER_TAG);
    }

    ItemStack createItem(ModifierDefinition definition, int amount) {
        return buildItem(definition, amount, true);
    }

    ItemStack createPreviewItem(ModifierDefinition definition) {
        return buildItem(definition, 1, false);
    }

    ModifierDefinition find(ItemStack item) {
        if (item == null || item.getType() == Material.AIR || !item.hasItemMeta()) {
            return null;
        }

        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return null;
        }

        ModifierDefinition tagged = findByTag(meta);
        if (tagged != null) {
            return tagged;
        }
        return findByNameAndMaterial(item, meta);
    }

    void give(Player player, ModifierDefinition definition, int amount) {
        int maxStack = Math.max(1, definition.getMaterial().getMaxStackSize());
        int remaining = Math.max(1, amount);
        PlayerInventory inventory = player.getInventory();

        while (remaining > 0) {
            int stackAmount = Math.min(maxStack, remaining);
            Map<Integer, ItemStack> leftovers = inventory.addItem(createItem(definition, stackAmount));
            for (ItemStack leftover : leftovers.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), leftover);
            }
            remaining -= stackAmount;
        }
    }

    boolean consumeOne(Player player, ModifierDefinition definition) {
        if (player.getGameMode() == GameMode.CREATIVE && !plugin.consumeInCreative()) {
            return true;
        }

        PlayerInventory inventory = player.getInventory();
        if (consumeStack(inventory.getItemInMainHand(), definition)) {
            clearMainHandIfEmpty(inventory);
            return true;
        }
        if (consumeStack(inventory.getItemInOffHand(), definition)) {
            clearOffHandIfEmpty(inventory);
            return true;
        }

        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack item = inventory.getItem(slot);
            if (consumeStack(item, definition)) {
                inventory.setItem(slot, item == null || item.getAmount() <= 0 ? null : item);
                return true;
            }
        }
        return false;
    }

    private ItemStack buildItem(ModifierDefinition definition, int amount, boolean tagged) {
        ItemStack item = new ItemStack(definition.getMaterial(), Math.max(1, amount));
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return item;
        }

        meta.setDisplayName(formatter.toLegacy(definition.getName()));
        meta.setLore(coloredLore(definition.getLore()));

        if (definition.isGlow()) {
            meta.addEnchant(Enchantment.DURABILITY, 1, true);
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        }
        if (definition.getCustomModelData() > 0) {
            meta.setCustomModelData(definition.getCustomModelData());
        }
        if (tagged) {
            meta.getPersistentDataContainer().set(modifierKey, PersistentDataType.STRING, definition.getId());
        }

        item.setItemMeta(meta);
        return item;
    }

    private List<String> coloredLore(List<String> lore) {
        List<String> result = new ArrayList<String>(lore.size());
        for (String line : lore) {
            result.add(formatter.toLegacy(line));
        }
        return result;
    }

    private ModifierDefinition findByTag(ItemMeta meta) {
        PersistentDataContainer container = meta.getPersistentDataContainer();
        return registry.find(container.get(modifierKey, PersistentDataType.STRING));
    }

    private ModifierDefinition findByNameAndMaterial(ItemStack item, ItemMeta meta) {
        if (!meta.hasDisplayName()) {
            return null;
        }

        String itemName = normalize(meta.getDisplayName());
        for (ModifierDefinition definition : registry.all()) {
            if (definition.getMaterial() == item.getType()
                    && normalize(formatter.toLegacy(definition.getName())).equals(itemName)) {
                return definition;
            }
        }
        return null;
    }

    private boolean consumeStack(ItemStack item, ModifierDefinition definition) {
        ModifierDefinition found = find(item);
        if (found == null || !found.getId().equals(definition.getId())) {
            return false;
        }

        item.setAmount(item.getAmount() - 1);
        return true;
    }

    private void clearMainHandIfEmpty(PlayerInventory inventory) {
        if (inventory.getItemInMainHand().getAmount() <= 0) {
            inventory.setItemInMainHand(new ItemStack(Material.AIR));
        }
    }

    private void clearOffHandIfEmpty(PlayerInventory inventory) {
        if (inventory.getItemInOffHand().getAmount() <= 0) {
            inventory.setItemInOffHand(new ItemStack(Material.AIR));
        }
    }

    private String normalize(String legacy) {
        String stripped = ChatColor.stripColor(legacy == null ? "" : legacy);
        return stripped == null ? "" : stripped.trim();
    }
}
