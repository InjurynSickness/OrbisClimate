package com.orbismc.orbisClimate.commands.subcommands;

import com.orbismc.orbisClimate.*;
import me.casperge.realisticseasons.calendar.Date;
import me.casperge.realisticseasons.season.Season;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class InfoCommand extends BaseSubCommand {

    public InfoCommand(OrbisClimate plugin) {
        super(plugin, "orbisclimate.info", true);
    }

    @Override
    protected boolean executeCommand(CommandSender sender, String[] args) {
        Player player = getPlayer(sender);

        WeatherForecast weatherForecast = plugin.getWeatherForecast();
        WindManager windManager = plugin.getWindManager();

        player.sendMessage(Component.text("=== Weather Information ===")
                .color(NamedTextColor.GOLD));

        // Current weather info
        WeatherForecast.WeatherType currentWeather = weatherForecast.getCurrentWeather(player.getWorld());
        player.sendMessage(Component.text("Current Weather: ")
                .color(NamedTextColor.AQUA)
                .append(Component.text(currentWeather.getDisplayName())
                        .color(NamedTextColor.WHITE)));

        // Show season information if RealisticSeasons is enabled
        if (weatherForecast.isRealisticSeasonsEnabled()) {
            Season currentSeason = weatherForecast.getCurrentSeason(player.getWorld());
            Date currentDate = weatherForecast.getCurrentDate(player.getWorld());

            if (currentSeason != null) {
                player.sendMessage(Component.text("Current Season: ")
                        .color(NamedTextColor.AQUA)
                        .append(Component.text(currentSeason.toString().toLowerCase())
                                .color(NamedTextColor.WHITE)));
            }

            if (currentDate != null) {
                String dateString = currentDate.getMonth() + "/" + currentDate.getDay() + "/" + currentDate.getYear();
                player.sendMessage(Component.text("Current Date: ")
                        .color(NamedTextColor.AQUA)
                        .append(Component.text(dateString)
                                .color(NamedTextColor.WHITE)));
            }
        }

        // Wind chances based on current weather
        String windChance = getWindChanceDescription(currentWeather);
        player.sendMessage(Component.text("Wind Chance: ")
                .color(NamedTextColor.GRAY)
                .append(Component.text(windChance)
                        .color(NamedTextColor.WHITE)));

        // Indoor/outdoor status
        boolean isIndoors = windManager.isPlayerIndoors(player);
        String locationText = isIndoors ? "Indoors (protected from weather)" : "Outdoors";
        player.sendMessage(Component.text("Location: ")
                .color(NamedTextColor.AQUA)
                .append(Component.text(locationText)
                        .color(NamedTextColor.WHITE)));

        // Show particle status
        boolean particlesEnabled = plugin.isPlayerParticlesEnabled(player);
        player.sendMessage(Component.text("Particles: ")
                .color(NamedTextColor.AQUA)
                .append(Component.text(particlesEnabled ? "Enabled" : "Disabled")
                        .color(particlesEnabled ? NamedTextColor.GREEN : NamedTextColor.RED))
                .append(Component.text(" (use /climate toggle to change)")
                        .color(NamedTextColor.GRAY)));

        // Show active effects
        if (!isIndoors) {
            boolean hasActiveWind = windManager.hasActiveWind(player.getWorld());
            player.sendMessage(Component.text("Wind Status: ")
                    .color(NamedTextColor.AQUA)
                    .append(Component.text(hasActiveWind ? "Active" : "Calm")
                            .color(hasActiveWind ? NamedTextColor.GREEN : NamedTextColor.GRAY)));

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

                // Show if in transition
                if (plugin.getWeatherProgressionManager().isInTransition(player.getWorld())) {
                    player.sendMessage(Component.text("Weather is transitioning...")
                            .color(NamedTextColor.YELLOW));
                }

                // Show upcoming weather transitions
                if (weatherForecast.getHoursUntilNextTransition(player.getWorld()) != -1) {
                    int hoursUntil = weatherForecast.getHoursUntilNextTransition(player.getWorld());
                    WeatherForecast.WeatherType nextWeather = weatherForecast.getNextTransitionWeather(player.getWorld());
                    if (nextWeather != null && hoursUntil <= 3) {
                        String timeDesc = hoursUntil == 0 ? "soon" : "in " + hoursUntil + " hour(s)";
                        player.sendMessage(Component.text("Next: " + nextWeather.getDisplayName() + " " + timeDesc)
                                .color(NamedTextColor.GRAY));
                    }
                }
            }
        }

        return true;
    }

    private String getWindChanceDescription(WeatherForecast.WeatherType weather) {
        switch (weather) {
            case THUNDERSTORM:
                return "100% wind chance";
            case HEAVY_RAIN:
            case LIGHT_RAIN:
                return "25% wind chance";
            case SNOW:
                return "15% wind chance";
            default:
                return "10% wind chance";
        }
    }

    @Override
    public String getDescription() {
        return "Show weather information for your location";
    }

    @Override
    public String getUsage() {
        return "/climate info";
    }
}