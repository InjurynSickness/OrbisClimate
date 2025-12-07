package com.orbismc.orbisClimate.utils;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.command.CommandSender;

/**
 * Message utility class using Adventure API
 */
public class MessageUtils {
    
    // Color constants
    public static final NamedTextColor PRIMARY = NamedTextColor.BLUE;
    public static final NamedTextColor SECONDARY = NamedTextColor.GREEN;
    public static final NamedTextColor ACCENT = NamedTextColor.GOLD;
    public static final NamedTextColor ERROR = NamedTextColor.RED;
    public static final NamedTextColor WARNING = NamedTextColor.YELLOW;
    public static final NamedTextColor SUCCESS = NamedTextColor.GREEN;
    public static final NamedTextColor MUTED = NamedTextColor.GRAY;
    public static final NamedTextColor INFO = NamedTextColor.AQUA;
    
    /**
     * Send a component message to a command sender
     */
    public static void send(CommandSender sender, Component message) {
        sender.sendMessage(message);
    }
    
    /**
     * Create a simple text component with color
     */
    public static Component text(String text, NamedTextColor color) {
        return Component.text(text).color(color);
    }
    
    /**
     * Create a prefixed OrbisClimate message
     */
    public static Component prefixed(String message) {
        return Component.text()
                .append(Component.text("[").color(MUTED))
                .append(Component.text("OrbisClimate").color(PRIMARY))
                .append(Component.text("] ").color(MUTED))
                .append(Component.text(message).color(NamedTextColor.WHITE))
                .build();
    }
    
    /**
     * Create a header
     */
    public static Component header(String title) {
        return Component.text()
                .append(Component.text("=== ").color(ACCENT))
                .append(Component.text(title).color(PRIMARY).decoration(TextDecoration.BOLD, true))
                .append(Component.text(" ===").color(ACCENT))
                .build();
    }
    
    /**
     * Create a success message
     */
    public static Component success(String message) {
        return Component.text()
                .append(Component.text("✓ ").color(SUCCESS))
                .append(Component.text(message).color(SUCCESS))
                .build();
    }
    
    /**
     * Create an error message
     */
    public static Component error(String message) {
        return Component.text()
                .append(Component.text("✗ ").color(ERROR))
                .append(Component.text(message).color(ERROR))
                .build();
    }
    
    /**
     * Create a warning message
     */
    public static Component warning(String message) {
        return Component.text()
                .append(Component.text("⚠ ").color(WARNING))
                .append(Component.text(message).color(WARNING))
                .build();
    }
    
    /**
     * Create an info line (label: value format)
     */
    public static Component infoLine(String label, String value) {
        return Component.text()
                .append(Component.text(label + ": ").color(INFO))
                .append(Component.text(value).color(NamedTextColor.WHITE))
                .build();
    }
    
    /**
     * Get weather symbol (no emojis, simple text)
     */
    public static String getWeatherSymbol(String weatherType) {
        switch (weatherType.toLowerCase()) {
            case "clear":
                return "Clear";
            case "light_rain":
                return "Light Rain";
            case "heavy_rain":
                return "Heavy Rain";
            case "thunderstorm":
                return "Thunderstorm";
            case "snow":
                return "Snow";
            case "blizzard":
                return "Blizzard";
            case "sandstorm":
                return "Sandstorm";
            default:
                return "Unknown";
        }
    }
}