package im.com.wellmodificator;

import org.bukkit.Material;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class ModifierDefinition {

    static final long FOREVER = -1L;

    private final String id;
    private final Material material;
    private final String name;
    private final List<String> lore;
    private final long durationMillis;
    private final List<String> permissions;
    private final boolean glow;
    private final int customModelData;

    ModifierDefinition(String id, Material material, String name, List<String> lore, long durationMillis,
                       List<String> permissions, boolean glow, int customModelData) {
        this.id = id;
        this.material = material;
        this.name = name;
        this.lore = Collections.unmodifiableList(new ArrayList<String>(lore));
        this.durationMillis = durationMillis;
        this.permissions = Collections.unmodifiableList(new ArrayList<String>(permissions));
        this.glow = glow;
        this.customModelData = customModelData;
    }

    String getId() {
        return this.id;
    }

    Material getMaterial() {
        return this.material;
    }

    String getName() {
        return this.name;
    }

    List<String> getLore() {
        return this.lore;
    }

    long getDurationMillis() {
        return this.durationMillis;
    }

    List<String> getPermissions() {
        return this.permissions;
    }

    boolean isGlow() {
        return this.glow;
    }

    int getCustomModelData() {
        return this.customModelData;
    }
}
