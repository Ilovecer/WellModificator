package im.com.wellmodificator;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

final class ModifierListener implements Listener {

    private final WellModificator plugin;
    private final ModifierRegistry registry;
    private final ModifierItemService itemService;
    private final ActiveModifierService activeModifiers;
    private final ConfirmMenuService confirmMenu;
    private final Set<UUID> activatingPlayers = Collections.synchronizedSet(new HashSet<UUID>());

    ModifierListener(WellModificator plugin, ModifierRegistry registry, ModifierItemService itemService,
                     ActiveModifierService activeModifiers, ConfirmMenuService confirmMenu) {
        this.plugin = plugin;
        this.registry = registry;
        this.itemService = itemService;
        this.activeModifiers = activeModifiers;
        this.confirmMenu = confirmMenu;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    private void onInteract(PlayerInteractEvent event) {
        if (!isRightClick(event.getAction()) || !isUsableHand(event.getHand())) {
            return;
        }

        ItemStack item = event.getItem();
        ModifierDefinition definition = itemService.find(item);
        if (definition == null) {
            return;
        }

        event.setCancelled(true);
        Player player = event.getPlayer();
        if (player.isSneaking()) {
            activate(player, definition);
            return;
        }
        confirmMenu.open(player, definition);
    }

    @EventHandler
    private void onInventoryClick(InventoryClickEvent event) {
        Inventory topInventory = event.getView().getTopInventory();
        if (!(topInventory.getHolder() instanceof ConfirmMenuHolder)) {
            return;
        }

        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player)) {
            return;
        }

        int rawSlot = event.getRawSlot();
        if (rawSlot < 0 || rawSlot >= topInventory.getSize()) {
            return;
        }

        Player player = (Player) event.getWhoClicked();
        ConfirmMenuHolder holder = (ConfirmMenuHolder) topInventory.getHolder();
        ModifierDefinition definition = registry.find(holder.getModifierId());
        if (definition == null) {
            player.closeInventory();
            return;
        }

        if (confirmMenu.isCancelSlot(rawSlot)) {
            player.closeInventory();
            return;
        }

        if (confirmMenu.isConfirmSlot(rawSlot)) {
            activate(player, definition);
        }
    }

    @EventHandler
    private void onInventoryDrag(InventoryDragEvent event) {
        Inventory topInventory = event.getView().getTopInventory();
        if (topInventory.getHolder() instanceof ConfirmMenuHolder) {
            event.setCancelled(true);
        }
    }

    private void activate(Player player, ModifierDefinition definition) {
        if (!activatingPlayers.add(player.getUniqueId())) {
            return;
        }
        try {
            if (!itemService.consumeOne(player, definition)) {
                plugin.sendMessage(player, "item-missing");
                return;
            }
            activeModifiers.activate(player, definition);
            player.closeInventory();
            plugin.sendMessage(player, "success");
        } finally {
            activatingPlayers.remove(player.getUniqueId());
        }
    }

    private boolean isRightClick(Action action) {
        return action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK;
    }

    private boolean isUsableHand(EquipmentSlot hand) {
        return hand == null || hand == EquipmentSlot.HAND || hand == EquipmentSlot.OFF_HAND;
    }
}
