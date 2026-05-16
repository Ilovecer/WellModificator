package im.com.wellmodificator;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

final class ConfirmMenuHolder implements InventoryHolder {

    private final String modifierId;
    private Inventory inventory;

    ConfirmMenuHolder(String modifierId) {
        this.modifierId = modifierId;
    }

    String getModifierId() {
        return this.modifierId;
    }

    void setInventory(Inventory inventory) {
        this.inventory = inventory;
    }

    @Override
    public Inventory getInventory() {
        return this.inventory;
    }
}
