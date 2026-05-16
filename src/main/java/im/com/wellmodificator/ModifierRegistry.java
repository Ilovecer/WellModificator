package im.com.wellmodificator;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class ModifierRegistry {

    private static final Pattern DURATION_PART = Pattern.compile("(\\d+)\\s*([smhdw])", Pattern.CASE_INSENSITIVE);
    private static final Set<String> FOREVER_ALIASES = Collections.unmodifiableSet(new HashSet<String>(
            Arrays.asList("-1", "forever", "permanent", "infinite", "\u043D\u0430\u0432\u0441\u0435\u0433\u0434\u0430")
    ));

    private final WellModificator plugin;
    private final Map<String, ModifierDefinition> definitions = new LinkedHashMap<String, ModifierDefinition>();

    ModifierRegistry(WellModificator plugin) {
        this.plugin = plugin;
    }

    void reload() {
        definitions.clear();
        ConfigurationSection section = plugin.getConfig().getConfigurationSection("modifiers");
        if (section == null) {
            return;
        }

        for (String rawId : section.getKeys(false)) {
            ConfigurationSection modifierSection = section.getConfigurationSection(rawId);
            if (modifierSection == null) {
                continue;
            }

            ModifierDefinition definition = readDefinition(rawId, modifierSection);
            definitions.put(definition.getId(), definition);
        }
    }

    ModifierDefinition find(String id) {
        return id == null ? null : definitions.get(id.toLowerCase(Locale.ROOT));
    }

    Collection<ModifierDefinition> all() {
        return Collections.unmodifiableCollection(definitions.values());
    }

    List<String> ids() {
        return new ArrayList<String>(definitions.keySet());
    }

    long parseDuration(String raw) {
        if (raw == null) {
            return TimeUnit.HOURS.toMillis(1);
        }

        String value = raw.trim().toLowerCase(Locale.ROOT);
        if (FOREVER_ALIASES.contains(value)) {
            return ModifierDefinition.FOREVER;
        }

        long total = 0L;
        Matcher matcher = DURATION_PART.matcher(value);
        while (matcher.find()) {
            total += toMillis(Long.parseLong(matcher.group(1)), matcher.group(2).charAt(0));
        }
        if (total > 0L) {
            return total;
        }

        try {
            return TimeUnit.SECONDS.toMillis(Long.parseLong(value));
        } catch (NumberFormatException ignored) {
            plugin.getLogger().warning("Invalid duration '" + raw + "', using 1h.");
            return TimeUnit.HOURS.toMillis(1);
        }
    }

    private ModifierDefinition readDefinition(String rawId, ConfigurationSection section) {
        String id = rawId.toLowerCase(Locale.ROOT);
        Material material = readMaterial(section.getString("material", "paper"));
        String name = section.getString("name", rawId);
        List<String> lore = section.getStringList("lore");
        List<String> permissions = cleanList(section.getStringList("permissions"));
        long durationMillis = parseDuration(section.getString("duration", "1h"));
        boolean glow = section.getBoolean("glow", false);
        int customModelData = section.getInt("custom-model-data", 0);

        return new ModifierDefinition(id, material, name, lore, durationMillis, permissions, glow, customModelData);
    }

    private long toMillis(long amount, char unit) {
        switch (Character.toLowerCase(unit)) {
            case 's':
                return TimeUnit.SECONDS.toMillis(amount);
            case 'm':
                return TimeUnit.MINUTES.toMillis(amount);
            case 'h':
                return TimeUnit.HOURS.toMillis(amount);
            case 'd':
                return TimeUnit.DAYS.toMillis(amount);
            case 'w':
                return TimeUnit.DAYS.toMillis(amount * 7L);
            default:
                return 0L;
        }
    }

    private Material readMaterial(String raw) {
        Material material = Material.matchMaterial(raw == null ? "" : raw.toUpperCase(Locale.ROOT));
        if (material == null) {
            plugin.getLogger().warning("Unknown material '" + raw + "', using PAPER.");
            return Material.PAPER;
        }
        return material;
    }

    private List<String> cleanList(List<String> input) {
        List<String> result = new ArrayList<String>();
        for (String value : input) {
            if (value != null && !value.trim().isEmpty()) {
                result.add(value.trim());
            }
        }
        return result;
    }
}
