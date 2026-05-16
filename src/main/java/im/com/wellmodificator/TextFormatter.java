package im.com.wellmodificator;

import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;

import java.util.Collections;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

final class TextFormatter {

    private final MiniMessage miniMessage;
    private final LegacyComponentSerializer legacySerializer;
    private final Logger logger;

    TextFormatter(Logger logger) {
        this.logger = logger;
        this.miniMessage = MiniMessage.miniMessage();
        this.legacySerializer = LegacyComponentSerializer.builder()
                .character(ChatColor.COLOR_CHAR)
                .hexColors()
                .useUnusualXRepeatedCharacterHexFormat()
                .build();
    }

    String toLegacy(String input) {
        return toLegacy(input, Collections.emptyMap());
    }

    String toLegacy(String input, Map<String, String> placeholders) {
        String raw = apply(input == null ? "" : input, placeholders == null ? Collections.emptyMap() : placeholders);
        try {
            return legacySerializer.serialize(miniMessage.deserialize(normalizeTags(legacyToMiniMessage(raw))));
        } catch (RuntimeException ex) {
            logger.log(Level.WARNING, "Failed to parse MiniMessage text: " + raw, ex);
            return ChatColor.translateAlternateColorCodes('&', raw);
        }
    }

    void send(CommandSender sender, String input, Map<String, String> placeholders) {
        sender.sendMessage(toLegacy(input, placeholders));
    }

    String strip(String input) {
        return ChatColor.stripColor(input == null ? "" : input);
    }

    private String apply(String input, Map<String, String> placeholders) {
        if (placeholders.isEmpty()) {
            return input;
        }

        String result = input;
        for (Map.Entry<String, String> entry : placeholders.entrySet()) {
            result = result.replace(entry.getKey(), entry.getValue());
        }
        return result;
    }

    private String normalizeTags(String input) {
        return input
                .replace("<st>", "<strikethrough>")
                .replace("</st>", "</strikethrough>")
                .replace("<b>", "<bold>")
                .replace("</b>", "</bold>");
    }

    private String legacyToMiniMessage(String input) {
        StringBuilder output = new StringBuilder(input.length());
        for (int index = 0; index < input.length(); index++) {
            char current = input.charAt(index);
            if ((current == '&' || current == ChatColor.COLOR_CHAR) && index + 1 < input.length()) {
                char code = Character.toLowerCase(input.charAt(index + 1));
                String tag = legacyTag(code);
                if (tag != null) {
                    output.append(tag);
                    index++;
                    continue;
                }
            }
            output.append(current);
        }
        return output.toString();
    }

    private String legacyTag(char code) {
        switch (code) {
            case '0': return "<black>";
            case '1': return "<dark_blue>";
            case '2': return "<dark_green>";
            case '3': return "<dark_aqua>";
            case '4': return "<dark_red>";
            case '5': return "<dark_purple>";
            case '6': return "<gold>";
            case '7': return "<gray>";
            case '8': return "<dark_gray>";
            case '9': return "<blue>";
            case 'a': return "<green>";
            case 'b': return "<aqua>";
            case 'c': return "<red>";
            case 'd': return "<light_purple>";
            case 'e': return "<yellow>";
            case 'f': return "<white>";
            case 'k': return "<obfuscated>";
            case 'l': return "<bold>";
            case 'm': return "<strikethrough>";
            case 'n': return "<underlined>";
            case 'o': return "<italic>";
            case 'r': return "<reset>";
            default: return null;
        }
    }
}
