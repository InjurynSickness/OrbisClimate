package com.orbismc.orbisClimate.commands.subcommands;

import com.orbismc.orbisClimate.OrbisClimate;
import com.orbismc.orbisClimate.WeatherSequence;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Arrays;
import java.util.List;

public class WeatherSequenceCommand extends BaseSubCommand {

    public WeatherSequenceCommand(OrbisClimate plugin) {
        super(plugin, "orbisclimate.weather", true);
    }

    @Override
    protected boolean executeCommand(CommandSender sender, String[] args) {
        Player player = getPlayer(sender);

        if (args.length == 0) {
            showSequenceHelp(player);
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "set":
                return handleSetSequenceWeather(player, args);
            case "list":
                return handleListWeatherTypes(player);
            case "current":
                return handleCurrentSequence(player);
            default:
                player.sendMessage(Component.text("Unknown sequence command! Use '/climate sequence' for help.")
                        .color(NamedTextColor.RED));
                return true;
        }
    }

    private void showSequenceHelp(Player player) {
        player.sendMessage(Component.text("=== Weather Sequence Commands ===")
                .color(NamedTextColor.GOLD));
        
        player.sendMessage(Component.text("/climate sequence set <type> [duration] - Set weather sequence")
                .color(NamedTextColor.YELLOW));
        player.sendMessage(Component.text("/climate sequence list - List all weather types")
                .color(NamedTextColor.YELLOW));
        player.sendMessage(Component.text("/climate sequence current - Show current sequence")
                .color(NamedTextColor.YELLOW));
        
        player.sendMessage(Component.text(""));
        player.sendMessage(Component.text("Note: Use 'sequence set' for wind variants, 'weather set' for basic types")
                .color(NamedTextColor.GRAY));
    }

    private boolean handleSetSequenceWeather(Player player, String[] args) {
        if (args.length < 2) {
            player.sendMessage(Component.text("Usage: /climate sequence set <type> [duration_minutes]")
                    .color(NamedTextColor.RED));
            return true;
        }

        String weatherTypeName = args[1].toLowerCase();
        WeatherSequence.WeatherType weatherType = parseSequenceWeatherType(weatherTypeName);

        if (weatherType == null) {
            player.sendMessage(Component.text("Invalid weather type! Use '/climate sequence list' to see all types.")
                    .color(NamedTextColor.RED));
            return true;
        }

        int duration = 10; // Default 10 minutes
        if (args.length >= 3) {
            try {
                duration = Integer.parseInt(args[2]);
                if (duration < 1 || duration > 120) {
                    player.sendMessage(Component.text("Duration must be between 1 and 120 minutes!")
                            .color(NamedTextColor.RED));
                    return true;
                }
            } catch (NumberFormatException e) {
                player.sendMessage(Component.text("Invalid duration! Must be a number.")
                        .color(NamedTextColor.RED));
                return true;
            }
        }

        // Force the weather sequence directly
        plugin.getWeatherForecast().getSequenceManager().forceWeatherSequence(player.getWorld(), weatherType, duration);
        
        player.sendMessage(Component.text("Weather sequence set to " + weatherType.getDisplayName() + 
            " for " + duration + " minutes in " + player.getWorld().getName())
                .color(NamedTextColor.GREEN));

        // Show wind status if applicable
        if (weatherType.hasWind()) {
            player.sendMessage(Component.text("Wind intensity: " + String.format("%.1f", weatherType.getWindIntensity() * 100) + "%")
                    .color(NamedTextColor.AQUA));
        }

        return true;
    }

    private boolean handleListWeatherTypes(Player player) {
        player.sendMessage(Component.text("=== All Weather Types ===")
                .color(NamedTextColor.GOLD));
        
        player.sendMessage(Component.text(""));
        player.sendMessage(Component.text("Base Weather Types:")
                .color(NamedTextColor.AQUA));
        
        showWeatherType(player, WeatherSequence.WeatherType.CLEAR);
        showWeatherType(player, WeatherSequence.WeatherType.LIGHT_RAIN);
        showWeatherType(player, WeatherSequence.WeatherType.HEAVY_RAIN);
        showWeatherType(player, WeatherSequence.WeatherType.THUNDERSTORM);
        showWeatherType(player, WeatherSequence.WeatherType.SNOW);
        
        player.sendMessage(Component.text(""));
        player.sendMessage(Component.text("Wind Weather Types:")
                .color(NamedTextColor.AQUA));
        
        showWeatherType(player, WeatherSequence.WeatherType.SUNNY_BREEZY);
        showWeatherType(player, WeatherSequence.WeatherType.SUNNY_WINDY);
        showWeatherType(player, WeatherSequence.WeatherType.RAINY_WINDY);
        showWeatherType(player, WeatherSequence.WeatherType.HEAVY_RAIN_WINDY);
        showWeatherType(player, WeatherSequence.WeatherType.THUNDERSTORM_WINDY);
        
        player.sendMessage(Component.text(""));
        player.sendMessage(Component.text("Transition Types (automatic):")
                .color(NamedTextColor.AQUA));
        
        showWeatherType(player, WeatherSequence.WeatherType.SKY_DARKENING);
        showWeatherType(player, WeatherSequence.WeatherType.CLOUD_BUILDUP);
        showWeatherType(player, WeatherSequence.WeatherType.DRIZZLE);
        showWeatherType(player, WeatherSequence.WeatherType.LIGHT_FLURRIES);
        
        return true;
    }

    private void showWeatherType(Player player, WeatherSequence.WeatherType weatherType) {
        StringBuilder builder = new StringBuilder();
        builder.append("  ").append(weatherType.getDisplayName());
        
        if (weatherType.hasWind()) {
            builder.append(" (Wind: ").append(String.format("%.0f%%", weatherType.getWindIntensity() * 100)).append(")");
        }
        
        if (weatherType.getRainIntensity() > 0) {
            builder.append(" (Rain: ").append(weatherType.getRainIntensity()).append(")");
        }
        
        if (weatherType.getThunderIntensity() > 0) {
            builder.append(" (Thunder)");
        }
        
        Component message = Component.text(builder.toString()).color(NamedTextColor.WHITE);
        player.sendMessage(message);
    }

    private boolean handleCurrentSequence(Player player) {
        WeatherSequence currentSequence = plugin.getWeatherForecast().getCurrentSequence(player.getWorld());
        WeatherSequence.WeatherPhase currentPhase = plugin.getWeatherForecast().getCurrentPhase(player.getWorld());
        
        player.sendMessage(Component.text("=== Current Weather Sequence ===")
                .color(NamedTextColor.GOLD));
        
        if (currentSequence == null) {
            player.sendMessage(Component.text("No active weather sequence")
                    .color(NamedTextColor.GRAY));
            return true;
        }
        
        player.sendMessage(Component.text("Sequence: " + currentSequence.getDescription())
                .color(NamedTextColor.WHITE));
        
        if (currentPhase != null) {
            double phaseProgress = currentPhase.getProgressPercent(System.currentTimeMillis()) * 100;
            double sequenceProgress = currentSequence.getSequenceProgress(System.currentTimeMillis()) * 100;
            
            player.sendMessage(Component.text("Current Phase: " + currentPhase.getWeatherType().getDisplayName())
                    .color(NamedTextColor.AQUA));
            player.sendMessage(Component.text("Phase Progress: " + String.format("%.1f%%", phaseProgress))
                    .color(NamedTextColor.YELLOW));
            player.sendMessage(Component.text("Sequence Progress: " + String.format("%.1f%%", sequenceProgress))
                    .color(NamedTextColor.YELLOW));
            
            // Show wind status
            if (currentPhase.getWeatherType().hasWind()) {
                player.sendMessage(Component.text("Wind Active: " + 
                    String.format("%.0f%% intensity", currentPhase.getWeatherType().getWindIntensity() * 100))
                        .color(NamedTextColor.GREEN));
            }
            
            // Show time remaining
            long timeRemaining = currentPhase.getEndTime() - System.currentTimeMillis();
            if (timeRemaining > 0) {
                int minutesRemaining = (int) (timeRemaining / (60 * 1000));
                player.sendMessage(Component.text("Time Remaining: " + minutesRemaining + " minutes")
                        .color(NamedTextColor.GRAY));
            }
        }
        
        return true;
    }

    private WeatherSequence.WeatherType parseSequenceWeatherType(String typeName) {
        switch (typeName.toLowerCase()) {
            // Base types
            case "clear":
                return WeatherSequence.WeatherType.CLEAR;
            case "light_rain":
            case "lightrain":
                return WeatherSequence.WeatherType.LIGHT_RAIN;
            case "heavy_rain":
            case "heavyrain":
                return WeatherSequence.WeatherType.HEAVY_RAIN;
            case "thunderstorm":
            case "thunder":
                return WeatherSequence.WeatherType.THUNDERSTORM;
            case "snow":
                return WeatherSequence.WeatherType.SNOW;
                
            // Wind variants
            case "sunny_breezy":
            case "sunnybreezy":
            case "breezy":
                return WeatherSequence.WeatherType.SUNNY_BREEZY;
            case "sunny_windy":
            case "sunnywindy":
            case "windy":
                return WeatherSequence.WeatherType.SUNNY_WINDY;
            case "rainy_windy":
            case "rainywindy":
            case "rain_windy":
                return WeatherSequence.WeatherType.RAINY_WINDY;
            case "heavy_rain_windy":
            case "heavyrainwindy":
            case "heavy_windy":
                return WeatherSequence.WeatherType.HEAVY_RAIN_WINDY;
            case "thunderstorm_windy":
            case "thunderstormwindy":
            case "thunder_windy":
            case "storm_windy":
                return WeatherSequence.WeatherType.THUNDERSTORM_WINDY;
                
            // Transition types (for testing)
            case "sky_darkening":
            case "darkening":
                return WeatherSequence.WeatherType.SKY_DARKENING;
            case "cloud_buildup":
            case "buildup":
                return WeatherSequence.WeatherType.CLOUD_BUILDUP;
            case "drizzle":
                return WeatherSequence.WeatherType.DRIZZLE;
            case "light_flurries":
            case "flurries":
                return WeatherSequence.WeatherType.LIGHT_FLURRIES;
                
            default:
                return null;
        }
    }

    @Override
    public List<String> getTabCompletions(CommandSender sender, String[] args) {
        if (args.length == 1) {
            return Arrays.asList("set", "list", "current");
        } else if (args.length == 2 && args[0].equalsIgnoreCase("set")) {
            return Arrays.asList(
                // Base types
                "clear", "light_rain", "heavy_rain", "thunderstorm", "snow",
                // Wind variants
                "sunny_breezy", "sunny_windy", "rainy_windy", "heavy_rain_windy", "thunderstorm_windy"
            );
        } else if (args.length == 3 && args[0].equalsIgnoreCase("set")) {
            return Arrays.asList("5", "10", "15", "30", "60");
        }
        return super.getTabCompletions(sender, args);
    }

    @Override
    public String getDescription() {
        return "Control weather sequences and wind variants";
    }

    @Override
    public String getUsage() {
        return "/climate sequence <set|list|current>";
    }
}