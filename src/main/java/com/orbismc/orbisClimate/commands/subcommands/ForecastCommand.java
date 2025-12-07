package com.orbismc.orbisClimate.commands.subcommands;

import com.orbismc.orbisClimate.OrbisClimate;
import com.orbismc.orbisClimate.WeatherForecast;
import com.orbismc.orbisClimate.WeatherProgressionManager;
import me.casperge.realisticseasons.calendar.Date;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Arrays;
import java.util.List;

public class ForecastCommand extends BaseSubCommand {

    public ForecastCommand(OrbisClimate plugin) {
        super(plugin, "orbisclimate.forecast", true);
    }

    @Override
    protected boolean executeCommand(CommandSender sender, String[] args) {
        Player player = getPlayer(sender);
        WeatherForecast weatherForecast = plugin.getWeatherForecast();
        
        // Check for detailed forecast argument
        boolean showDetailed = args.length > 0 && args[0].equalsIgnoreCase("detailed");
        
        if (showDetailed) {
            return showDetailedForecast(player, weatherForecast);
        } else {
            return showStandardForecast(player, weatherForecast);
        }
    }
    
    private boolean showStandardForecast(Player player, WeatherForecast weatherForecast) {
        WeatherForecast.DetailedForecast forecast = weatherForecast.getForecast(player.getWorld());

        if (forecast == null) {
            player.sendMessage(Component.text("No forecast available for this world yet!")
                    .color(NamedTextColor.RED));
            return true;
        }

        // Build header with date and season info
        String headerText = "Weather Forecast";

        if (weatherForecast.isRealisticSeasonsEnabled() && forecast.getDate() != null) {
            Date date = forecast.getDate();
            String dateStr = date.getMonth() + "/" + date.getDay() + "/" + date.getYear();
            headerText += " - " + dateStr;

            if (forecast.getSeason() != null) {
                headerText += " (" + forecast.getSeason().toString().toLowerCase() + ")";
            }
        }

        player.sendMessage(Component.text("=== " + headerText + " ===")
                .color(NamedTextColor.GOLD));

        // Show forecast periods
        player.sendMessage(Component.text("Morning (6AM-12PM): ")
                .color(NamedTextColor.YELLOW)
                .append(Component.text(forecast.getMorningWeather().getDisplayName())
                        .color(NamedTextColor.WHITE)));
        
        player.sendMessage(Component.text("Afternoon (12PM-6PM): ")
                .color(NamedTextColor.YELLOW)
                .append(Component.text(forecast.getAfternoonWeather().getDisplayName())
                        .color(NamedTextColor.WHITE)));
        
        player.sendMessage(Component.text("Evening (6PM-12AM): ")
                .color(NamedTextColor.YELLOW)
                .append(Component.text(forecast.getEveningWeather().getDisplayName())
                        .color(NamedTextColor.WHITE)));
        
        player.sendMessage(Component.text("Night (12AM-6AM): ")
                .color(NamedTextColor.YELLOW)
                .append(Component.text(forecast.getNightWeather().getDisplayName())
                        .color(NamedTextColor.WHITE)));

        // Show current status
        WeatherForecast.WeatherType currentWeather = weatherForecast.getCurrentWeather(player.getWorld());
        int currentHour = getCurrentHour(player, weatherForecast);
        
        player.sendMessage(Component.text("Current Time: ")
                .color(NamedTextColor.AQUA)
                .append(Component.text(String.format("%02d:00", currentHour))
                        .color(NamedTextColor.WHITE)));
        
        player.sendMessage(Component.text("Current Weather: ")
                .color(NamedTextColor.AQUA)
                .append(Component.text(currentWeather.getDisplayName())
                        .color(NamedTextColor.WHITE)));
        
        // Weather progression status
        if (plugin.getWeatherProgressionManager() != null) {
            WeatherProgressionManager.WeatherProgression progression =
                    plugin.getWeatherProgressionManager().getWorldProgression(player.getWorld());
            if (progression != WeatherProgressionManager.WeatherProgression.CLEAR) {
                String progressionName = progression.name().toLowerCase().replace("_", " ");
                player.sendMessage(Component.text("Weather Stage: ")
                        .color(NamedTextColor.AQUA)
                        .append(Component.text(progressionName)
                                .color(NamedTextColor.WHITE)));
            }
            
            // Show transition status
            if (plugin.getWeatherProgressionManager().isInTransition(player.getWorld())) {
                player.sendMessage(Component.text("Weather is transitioning")
                        .color(NamedTextColor.YELLOW));
            }
        }
        
        // Show next transition
        WeatherForecast.WeatherType nextWeather = getNextTransition(forecast, currentHour);
        if (nextWeather != null && !nextWeather.equals(currentWeather)) {
            int nextTransitionHour = getNextTransitionHour(forecast, currentHour);
            int hoursUntil = nextTransitionHour > currentHour ? 
                nextTransitionHour - currentHour : 
                (24 - currentHour) + nextTransitionHour;
            
            String timeDesc = hoursUntil == 0 ? "this hour" : 
                             hoursUntil == 1 ? "next hour" : 
                             "in " + hoursUntil + " hours";
            
            player.sendMessage(Component.text("Next change: " + nextWeather.getDisplayName() + " " + timeDesc + 
                " (" + String.format("%02d:00", nextTransitionHour) + ")")
                    .color(NamedTextColor.GRAY));
        }
        
        // Show clickable detailed option
        player.sendMessage(Component.text("Use '/climate forecast detailed' for hour-by-hour forecast")
                .color(NamedTextColor.GRAY));

        return true;
    }
    
    private boolean showDetailedForecast(Player player, WeatherForecast weatherForecast) {
        WeatherForecast.DetailedForecast forecast = weatherForecast.getForecast(player.getWorld());

        if (forecast == null) {
            player.sendMessage(Component.text("No detailed forecast available for this world yet!")
                    .color(NamedTextColor.RED));
            return true;
        }
        
        // Header
        String headerText = "24-Hour Detailed Forecast";
        if (weatherForecast.isRealisticSeasonsEnabled() && forecast.getDate() != null) {
            Date date = forecast.getDate();
            String dateStr = date.getMonth() + "/" + date.getDay() + "/" + date.getYear();
            headerText += " - " + dateStr;
        }
        
        player.sendMessage(Component.text("=== " + headerText + " ===")
                .color(NamedTextColor.GOLD));
        
        int currentHour = getCurrentHour(player, weatherForecast);
        
        // Show hour-by-hour forecast
        player.sendMessage(Component.text("Hour-by-Hour Forecast:")
                .color(NamedTextColor.AQUA));
        
        // Create forecast grid
        for (int startHour = 0; startHour < 24; startHour += 6) {
            StringBuilder lineBuilder = new StringBuilder();
            
            for (int hour = startHour; hour < Math.min(startHour + 6, 24); hour++) {
                WeatherForecast.WeatherType weather = forecast.getWeatherForHour(hour);
                boolean isTransition = forecast.isTransitionHour(hour);
                boolean isCurrent = (hour == currentHour);
                
                // Format hour display
                String hourDisplay;
                if (isCurrent) {
                    hourDisplay = ">" + String.format("%02d", hour) + ":" + getWeatherSymbol(weather) + " ";
                } else if (isTransition) {
                    hourDisplay = "*" + String.format("%02d", hour) + ":" + getWeatherSymbol(weather) + " ";
                } else {
                    hourDisplay = " " + String.format("%02d", hour) + ":" + getWeatherSymbol(weather) + " ";
                }
                
                lineBuilder.append(hourDisplay);
            }
            
            // Create colored component based on content
            Component lineComponent;
            String line = lineBuilder.toString();
            if (line.contains(">")) {
                lineComponent = Component.text(line).color(NamedTextColor.GREEN);
            } else if (line.contains("*")) {
                lineComponent = Component.text(line).color(NamedTextColor.YELLOW);
            } else {
                lineComponent = Component.text(line).color(NamedTextColor.WHITE);
            }
            
            player.sendMessage(lineComponent);
        }
        
        // Legend
        player.sendMessage(Component.text("Legend: ")
                .color(NamedTextColor.GRAY)
                .append(Component.text(">Current ")
                        .color(NamedTextColor.GREEN))
                .append(Component.text("*Transition ")
                        .color(NamedTextColor.YELLOW))
                .append(Component.text(" Regular")
                        .color(NamedTextColor.WHITE)));
        
        // Symbols legend
        player.sendMessage(Component.text("Symbols: S=Clear R=Rain T=Storm N=Snow B=Blizzard D=Sand")
                .color(NamedTextColor.GRAY));
        
        // Current status
        WeatherForecast.WeatherType currentWeather = weatherForecast.getCurrentWeather(player.getWorld());
        player.sendMessage(Component.text("Currently: ")
                .color(NamedTextColor.AQUA)
                .append(Component.text(currentWeather.getDisplayName() + " at " + String.format("%02d:00", currentHour))
                        .color(NamedTextColor.WHITE)));
        
        // Progression status for detailed forecast
        if (plugin.getWeatherProgressionManager() != null) {
            WeatherProgressionManager.WeatherProgression progression = 
                plugin.getWeatherProgressionManager().getWorldProgression(player.getWorld());
                
            String progressionName = progression.name().toLowerCase().replace("_", " ");
            player.sendMessage(Component.text("Progression Stage: ")
                    .color(NamedTextColor.AQUA)
                    .append(Component.text(progressionName)
                            .color(NamedTextColor.WHITE)));
            
            if (plugin.getWeatherProgressionManager().isInTransition(player.getWorld())) {
                player.sendMessage(Component.text("Weather transition in progress")
                        .color(NamedTextColor.YELLOW));
            }
        }
        
        return true;
    }
    
    private String getWeatherSymbol(WeatherForecast.WeatherType weather) {
        switch (weather) {
            case CLEAR: return "S";
            case LIGHT_RAIN: return "R";
            case HEAVY_RAIN: return "R";
            case THUNDERSTORM: return "T";
            case SNOW: return "N";
            default: return "?";
        }
    }
    
    private WeatherForecast.WeatherType getNextTransition(WeatherForecast.DetailedForecast forecast, int currentHour) {
        for (int hour = currentHour + 1; hour < 24; hour++) {
            if (forecast.isTransitionHour(hour)) {
                return forecast.getWeatherForHour(hour);
            }
        }
        // Check next day (hour 0-5)
        for (int hour = 0; hour <= currentHour; hour++) {
            if (forecast.isTransitionHour(hour)) {
                return forecast.getWeatherForHour(hour);
            }
        }
        return null;
    }
    
    private int getNextTransitionHour(WeatherForecast.DetailedForecast forecast, int currentHour) {
        for (int hour = currentHour + 1; hour < 24; hour++) {
            if (forecast.isTransitionHour(hour)) {
                return hour;
            }
        }
        // Check next day
        for (int hour = 0; hour <= currentHour; hour++) {
            if (forecast.isTransitionHour(hour)) {
                return hour;
            }
        }
        return -1;
    }
    
    private int getCurrentHour(Player player, WeatherForecast weatherForecast) {
        if (weatherForecast.isRealisticSeasonsEnabled()) {
            return plugin.getWeatherForecast().getCurrentHour(player.getWorld());
        } else {
            long timeOfDay = player.getWorld().getTime() % 24000;
            return (int) ((timeOfDay + 6000) / 1000) % 24;
        }
    }

    @Override
    public List<String> getTabCompletions(CommandSender sender, String[] args) {
        if (args.length == 1) {
            return Arrays.asList("detailed");
        }
        return super.getTabCompletions(sender, args);
    }

    @Override
    public String getDescription() {
        return "Show the weather forecast (use 'detailed' for hour-by-hour)";
    }

    @Override
    public String getUsage() {
        return "/climate forecast [detailed]";
    }
}