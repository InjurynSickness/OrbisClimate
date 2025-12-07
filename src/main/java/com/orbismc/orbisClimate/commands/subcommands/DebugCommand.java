package com.orbismc.orbisClimate.commands.subcommands;

import com.orbismc.orbisClimate.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class DebugCommand extends BaseSubCommand {

    public DebugCommand(OrbisClimate plugin) {
        super(plugin, "orbisclimate.debug", true);
    }

    @Override
    protected boolean executeCommand(CommandSender sender, String[] args) {
        Player player = getPlayer(sender);

        // Header
        Component header = Component.text("=== Debug Information ===")
                .color(NamedTextColor.GOLD)
                .decoration(TextDecoration.BOLD, true);
        player.sendMessage(header);

        // Manager status
        Component managersTitle = Component.text("Managers Loaded:")
                .color(NamedTextColor.AQUA);
        player.sendMessage(managersTitle);

        player.sendMessage(Component.text("  WindManager: ")
                .color(NamedTextColor.WHITE)
                .append(Component.text(plugin.getWindManager() != null ? "✓" : "✗")
                        .color(plugin.getWindManager() != null ? NamedTextColor.GREEN : NamedTextColor.RED)));

        player.sendMessage(Component.text("  WeatherProgressionManager: ")
                .color(NamedTextColor.WHITE)
                .append(Component.text(plugin.getWeatherProgressionManager() != null ? "✓" : "✗")
                        .color(plugin.getWeatherProgressionManager() != null ? NamedTextColor.GREEN : NamedTextColor.RED)));

        // Current values
        Component valuesTitle = Component.text("Current Values:")
                .color(NamedTextColor.AQUA);
        player.sendMessage(valuesTitle);

        WeatherForecast.WeatherType currentWeather = plugin.getWeatherForecast().getCurrentWeather(player.getWorld());
        player.sendMessage(Component.text("  World Weather: ")
                .color(NamedTextColor.WHITE)
                .append(Component.text(currentWeather.getDisplayName())
                        .color(NamedTextColor.YELLOW)));

        boolean isIndoors = plugin.getWindManager().isPlayerIndoors(player);
        player.sendMessage(Component.text("  Indoors: ")
                .color(NamedTextColor.WHITE)
                .append(Component.text(String.valueOf(isIndoors))
                        .color(isIndoors ? NamedTextColor.GREEN : NamedTextColor.RED)));

        boolean particlesEnabled = plugin.isPlayerParticlesEnabled(player);
        player.sendMessage(Component.text("  Particles Enabled: ")
                .color(NamedTextColor.WHITE)
                .append(Component.text(String.valueOf(particlesEnabled))
                        .color(particlesEnabled ? NamedTextColor.GREEN : NamedTextColor.RED)));

        // Weather progression debug info
        if (plugin.getWeatherProgressionManager() != null) {
            Component progressionTitle = Component.text("Weather Progression:")
                    .color(NamedTextColor.AQUA);
            player.sendMessage(progressionTitle);
            
            WeatherProgressionManager.WeatherProgression progression = 
                plugin.getWeatherProgressionManager().getWorldProgression(player.getWorld());
            player.sendMessage(Component.text("  Current Stage: ")
                    .color(NamedTextColor.WHITE)
                    .append(Component.text(progression.name())
                            .color(NamedTextColor.YELLOW)));
            
            boolean inTransition = plugin.getWeatherProgressionManager().isInTransition(player.getWorld());
            player.sendMessage(Component.text("  In Transition: ")
                    .color(NamedTextColor.WHITE)
                    .append(Component.text(String.valueOf(inTransition))
                            .color(inTransition ? NamedTextColor.YELLOW : NamedTextColor.GREEN)));
            
            // Show forecast integration info
            WeatherForecast.DetailedForecast forecast = plugin.getWeatherForecast().getForecast(player.getWorld());
            if (forecast != null) {
                int currentHour = plugin.getWeatherForecast().getCurrentHour(player.getWorld());
                boolean isTransitionHour = forecast.isTransitionHour(currentHour);
                player.sendMessage(Component.text("  Forecast Transition Hour: ")
                        .color(NamedTextColor.WHITE)
                        .append(Component.text(String.valueOf(isTransitionHour))
                                .color(isTransitionHour ? NamedTextColor.YELLOW : NamedTextColor.GREEN)));
                
                int hoursUntil = plugin.getWeatherForecast().getHoursUntilNextTransition(player.getWorld());
                if (hoursUntil != -1) {
                    WeatherForecast.WeatherType nextWeather = plugin.getWeatherForecast().getNextTransitionWeather(player.getWorld());
                    String nextWeatherName = nextWeather != null ? nextWeather.getDisplayName() : "Unknown";
                    player.sendMessage(Component.text("  Next Transition: ")
                            .color(NamedTextColor.WHITE)
                            .append(Component.text(nextWeatherName + " in " + hoursUntil + "h")
                                    .color(NamedTextColor.YELLOW)));
                }
            }
            
            // Show progression configuration
            boolean enhancedTransitions = plugin.getConfig().getBoolean("weather_progression.enhanced_transitions.enabled", true);
            player.sendMessage(Component.text("  Enhanced Transitions: ")
                    .color(NamedTextColor.WHITE)
                    .append(Component.text(String.valueOf(enhancedTransitions))
                            .color(enhancedTransitions ? NamedTextColor.GREEN : NamedTextColor.RED)));
        }

        // System info
        Component systemTitle = Component.text("System:")
                .color(NamedTextColor.AQUA);
        player.sendMessage(systemTitle);

        player.sendMessage(Component.text("  Online Players: ")
                .color(NamedTextColor.WHITE)
                .append(Component.text(String.valueOf(player.getServer().getOnlinePlayers().size()))
                        .color(NamedTextColor.YELLOW)));

        player.sendMessage(Component.text("  World: ")
                .color(NamedTextColor.WHITE)
                .append(Component.text(player.getWorld().getName())
                        .color(NamedTextColor.YELLOW)));

        Runtime runtime = Runtime.getRuntime();
        long maxMemory = runtime.maxMemory() / 1024 / 1024;
        long totalMemory = runtime.totalMemory() / 1024 / 1024;
        long freeMemory = runtime.freeMemory() / 1024 / 1024;
        long usedMemory = totalMemory - freeMemory;
        double memoryPercent = (double) usedMemory / maxMemory * 100;

        player.sendMessage(Component.text("  Memory: ")
                .color(NamedTextColor.WHITE)
                .append(Component.text(usedMemory + "MB/" + maxMemory + "MB (" + String.format("%.1f%%", memoryPercent) + ")")
                        .color(NamedTextColor.YELLOW)));

        // Show debug logging status
        if (plugin.getConfig().getBoolean("debug.weather_progression.include_in_debug_commands", true)) {
            Component debugTitle = Component.text("Debug Logging:")
                    .color(NamedTextColor.AQUA);
            player.sendMessage(debugTitle);

            boolean weatherTransitions = plugin.getConfig().getBoolean("debug.log_weather_transitions", false);
            player.sendMessage(Component.text("  Weather Transitions: ")
                    .color(NamedTextColor.WHITE)
                    .append(Component.text(String.valueOf(weatherTransitions))
                            .color(weatherTransitions ? NamedTextColor.GREEN : NamedTextColor.RED)));

            boolean progressionChanges = plugin.getConfig().getBoolean("debug.weather_progression.log_progression_changes", false);
            player.sendMessage(Component.text("  Progression Changes: ")
                    .color(NamedTextColor.WHITE)
                    .append(Component.text(String.valueOf(progressionChanges))
                            .color(progressionChanges ? NamedTextColor.GREEN : NamedTextColor.RED)));
        }

        return true;
    }

    @Override
    public String getDescription() {
        return "Show detailed debug information";
    }

    @Override
    public String getUsage() {
        return "/climate debug";
    }
}