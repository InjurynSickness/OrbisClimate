package com.orbismc.orbisClimate.commands.subcommands;

import com.orbismc.orbisClimate.OrbisClimate;
import com.orbismc.orbisClimate.WeatherForecast;
import com.orbismc.orbisClimate.WeatherProgressionManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Arrays;
import java.util.List;

public class WeatherCommand extends BaseSubCommand {

    public WeatherCommand(OrbisClimate plugin) {
        super(plugin, "orbisclimate.weather", true);
    }

    @Override
    protected boolean executeCommand(CommandSender sender, String[] args) {
        Player player = getPlayer(sender);

        if (args.length == 0) {
            showWeatherHelp(player);
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "set":
                return handleSetWeather(player, args);
            case "clear":
                return handleClearWeather(player);
            case "info":
                return handleWeatherInfo(player);
            case "progression":
                return handleProgressionInfo(player);
            default:
                player.sendMessage(Component.text("Unknown weather command! Use '/climate weather' for help.")
                        .color(NamedTextColor.RED));
                return true;
        }
    }

    private void showWeatherHelp(Player player) {
        player.sendMessage(Component.text("=== Weather Control Commands ===")
                .color(NamedTextColor.GOLD));
        
        player.sendMessage(Component.text("/climate weather set <type> [duration] - Set weather manually")
                .color(NamedTextColor.YELLOW));
        player.sendMessage(Component.text("/climate weather clear - Clear weather locks")
                .color(NamedTextColor.YELLOW));
        player.sendMessage(Component.text("/climate weather info - Show detailed weather info")
                .color(NamedTextColor.YELLOW));
        player.sendMessage(Component.text("/climate weather progression - Show progression info")
                .color(NamedTextColor.YELLOW));
        
        player.sendMessage(Component.text(""));
        player.sendMessage(Component.text("Available Weather Types:")
                .color(NamedTextColor.AQUA));
        player.sendMessage(Component.text("Base: clear, light_rain, heavy_rain, thunderstorm, snow")
                .color(NamedTextColor.WHITE));
        player.sendMessage(Component.text("Wind: sunny_breezy, sunny_windy, rainy_windy, heavy_rain_windy, thunderstorm_windy")
                .color(NamedTextColor.WHITE));
    }

    private boolean handleSetWeather(Player player, String[] args) {
        if (args.length < 2) {
            player.sendMessage(Component.text("Usage: /climate weather set <type> [duration_minutes]")
                    .color(NamedTextColor.RED));
            return true;
        }

        String weatherTypeName = args[1].toLowerCase();
        WeatherForecast.WeatherType weatherType = parseWeatherType(weatherTypeName);

        if (weatherType == null) {
            player.sendMessage(Component.text("Invalid weather type!")
                    .color(NamedTextColor.RED));
            player.sendMessage(Component.text("Valid types: clear, light_rain, heavy_rain, thunderstorm, snow, blizzard, sandstorm")
                    .color(NamedTextColor.GRAY));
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

        plugin.getWeatherForecast().setWeather(player.getWorld(), weatherType, duration);
        player.sendMessage(Component.text("Weather set to " + weatherType.getDisplayName() + 
            " for " + duration + " minutes in " + player.getWorld().getName())
                .color(NamedTextColor.GREEN));

        return true;
    }

    private boolean handleClearWeather(Player player) {
        plugin.getWeatherForecast().clearWeatherLock(player.getWorld());
        player.sendMessage(Component.text("Weather lock cleared for " + player.getWorld().getName())
                .color(NamedTextColor.GREEN));
        player.sendMessage(Component.text("Weather will now follow the natural forecast.")
                .color(NamedTextColor.GRAY));
        return true;
    }

    private boolean handleWeatherInfo(Player player) {
        player.sendMessage(Component.text("=== Detailed Weather Information ===")
                .color(NamedTextColor.GOLD));

        WeatherForecast weatherForecast = plugin.getWeatherForecast();

        // Current weather state
        WeatherForecast.WeatherType currentWeather = weatherForecast.getCurrentWeather(player.getWorld());
        player.sendMessage(Component.text("Current Weather: ")
                .color(NamedTextColor.AQUA)
                .append(Component.text(currentWeather.getDisplayName())
                        .color(NamedTextColor.WHITE)));

        // Minecraft weather state
        player.sendMessage(Component.text("MC Storm: ")
                .color(NamedTextColor.AQUA)
                .append(Component.text(String.valueOf(player.getWorld().hasStorm()))
                        .color(NamedTextColor.WHITE)));
        
        player.sendMessage(Component.text("MC Thunder: ")
                .color(NamedTextColor.AQUA)
                .append(Component.text(String.valueOf(player.getWorld().isThundering()))
                        .color(NamedTextColor.WHITE)));
        
        int weatherDuration = player.getWorld().getWeatherDuration() / 20;
        player.sendMessage(Component.text("Weather Duration: ")
                .color(NamedTextColor.AQUA)
                .append(Component.text(weatherDuration + " seconds")
                        .color(NamedTextColor.WHITE)));

        if (player.getWorld().isThundering()) {
            int thunderDuration = player.getWorld().getThunderDuration() / 20;
            player.sendMessage(Component.text("Thunder Duration: ")
                    .color(NamedTextColor.AQUA)
                    .append(Component.text(thunderDuration + " seconds")
                            .color(NamedTextColor.WHITE)));
        }

        // Time information
        long time = player.getWorld().getTime();
        int hour = (int) (((time + 6000) % 24000) / 1000);
        player.sendMessage(Component.text("Current Hour: ")
                .color(NamedTextColor.AQUA)
                .append(Component.text(hour + ":00")
                        .color(NamedTextColor.WHITE)));
        
        // Forecast transition status
        if (weatherForecast.isTransitionHour(player.getWorld())) {
            player.sendMessage(Component.text("Current hour is a forecast transition hour")
                    .color(NamedTextColor.YELLOW));
        }

        // Show active weather systems
        player.sendMessage(Component.text(""));
        player.sendMessage(Component.text("Active Weather Systems:")
                .color(NamedTextColor.AQUA));
        player.sendMessage(Component.text("  Wind: " + 
            (plugin.getWindManager().hasActiveWind(player.getWorld()) ? "Active" : "Inactive"))
                .color(NamedTextColor.WHITE));

        // Weather progression
        if (plugin.getWeatherProgressionManager() != null) {
            player.sendMessage(Component.text(""));
            showProgressionStatus(player);
        }

        return true;
    }
    
    private void showProgressionStatus(Player player) {
        WeatherProgressionManager.WeatherProgression progression =
            plugin.getWeatherProgressionManager().getWorldProgression(player.getWorld());
        String progressionName = progression.name().toLowerCase().replace("_", " ");
        
        player.sendMessage(Component.text("Weather Progression: ")
                .color(NamedTextColor.AQUA)
                .append(Component.text(progressionName)
                        .color(NamedTextColor.WHITE)));

        if (plugin.getWeatherProgressionManager().isInTransition(player.getWorld())) {
            player.sendMessage(Component.text("Progression transition active")
                    .color(NamedTextColor.YELLOW));
        }
        
        // Show upcoming transitions
        WeatherForecast weatherForecast = plugin.getWeatherForecast();
        int hoursUntil = weatherForecast.getHoursUntilNextTransition(player.getWorld());
        if (hoursUntil != -1 && hoursUntil <= 3) {
            WeatherForecast.WeatherType nextWeather = weatherForecast.getNextTransitionWeather(player.getWorld());
            if (nextWeather != null) {
                String timeDesc = hoursUntil == 0 ? "this hour" : "in " + hoursUntil + " hour(s)";
                player.sendMessage(Component.text("Next transition: " + nextWeather.getDisplayName() + " " + timeDesc)
                        .color(NamedTextColor.GRAY));
            }
        }
    }

    private boolean handleProgressionInfo(Player player) {
        if (plugin.getWeatherProgressionManager() == null) {
            player.sendMessage(Component.text("Weather progression system not available!")
                    .color(NamedTextColor.RED));
            return true;
        }
        
        player.sendMessage(Component.text("=== Weather Progression Information ===")
                .color(NamedTextColor.GOLD));
        
        WeatherProgressionManager.WeatherProgression progression = 
            plugin.getWeatherProgressionManager().getWorldProgression(player.getWorld());
        String progressionName = progression.name().toLowerCase().replace("_", " ");
        
        player.sendMessage(Component.text("Current Stage: ")
                .color(NamedTextColor.AQUA)
                .append(Component.text(progressionName)
                        .color(NamedTextColor.WHITE)));
        
        boolean inTransition = plugin.getWeatherProgressionManager().isInTransition(player.getWorld());
        if (inTransition) {
            player.sendMessage(Component.text("Weather is transitioning")
                    .color(NamedTextColor.YELLOW));
        }
        
        // Show forecast integration status
        WeatherForecast.DetailedForecast forecast = plugin.getWeatherForecast().getForecast(player.getWorld());
        if (forecast != null) {
            player.sendMessage(Component.text(""));
            player.sendMessage(Component.text("Forecast Integration:")
                    .color(NamedTextColor.AQUA));
            
            int currentHour = plugin.getWeatherForecast().getCurrentHour(player.getWorld());
            boolean isTransitionHour = forecast.isTransitionHour(currentHour);
            
            player.sendMessage(Component.text("  Current hour is transition: " + 
                (isTransitionHour ? "Yes" : "No"))
                    .color(NamedTextColor.WHITE));
            
            // Show next forecast transition
            int hoursUntil = plugin.getWeatherForecast().getHoursUntilNextTransition(player.getWorld());
            if (hoursUntil != -1) {
                WeatherForecast.WeatherType nextWeather = plugin.getWeatherForecast().getNextTransitionWeather(player.getWorld());
                
                String timeDesc = hoursUntil == 0 ? "this hour" : 
                                 hoursUntil == 1 ? "next hour" : 
                                 "in " + hoursUntil + " hours";
                
                player.sendMessage(Component.text("  Next forecast transition: " + 
                    nextWeather.getDisplayName() + " " + timeDesc)
                        .color(NamedTextColor.WHITE));
            }
        }
        
        return true;
    }

    private WeatherForecast.WeatherType parseWeatherType(String typeName) {
        switch (typeName.toLowerCase()) {
            case "clear":
                return WeatherForecast.WeatherType.CLEAR;
            case "light_rain":
            case "lightrain":
            case "light":
                return WeatherForecast.WeatherType.LIGHT_RAIN;
            case "heavy_rain":
            case "heavyrain":
            case "heavy":
            case "rain":
                return WeatherForecast.WeatherType.HEAVY_RAIN;
            case "thunderstorm":
            case "thunder":
            case "storm":
                return WeatherForecast.WeatherType.THUNDERSTORM;
            case "snow":
                return WeatherForecast.WeatherType.SNOW;
            default:
                return null;
        }
    }

    @Override
    public List<String> getTabCompletions(CommandSender sender, String[] args) {
        if (args.length == 1) {
            return Arrays.asList("set", "clear", "info", "progression");
        } else if (args.length == 2 && args[0].equalsIgnoreCase("set")) {
            return Arrays.asList("clear", "light_rain", "heavy_rain", "thunderstorm", "snow");
        } else if (args.length == 3 && args[0].equalsIgnoreCase("set")) {
            return Arrays.asList("5", "10", "15", "30", "60");
        }
        return super.getTabCompletions(sender, args);
    }

    @Override
    public String getDescription() {
        return "Control and monitor weather systems";
    }

    @Override
    public String getUsage() {
        return "/climate weather <set|clear|info|progression>";
    }
}