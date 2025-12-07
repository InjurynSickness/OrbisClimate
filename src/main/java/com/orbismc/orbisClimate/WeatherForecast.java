package com.orbismc.orbisClimate;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Map;

/**
 * Updated WeatherForecast that uses the new WeatherSequence system
 * instead of rigid hourly forecasts
 */
public class WeatherForecast {

    // Legacy WeatherType enum - kept for backward compatibility with existing code
    // but maps to the new WeatherSequence.WeatherType
    public enum WeatherType {
        CLEAR("Clear", 0, 0),
        LIGHT_RAIN("Light Rain", 1, 0),
        HEAVY_RAIN("Heavy Rain", 2, 0),
        THUNDERSTORM("Thunderstorm", 2, 1),
        SNOW("Snow", 1, 0);

        private final String displayName;
        private final int rainIntensity;
        private final int thunderIntensity;

        WeatherType(String displayName, int rainIntensity, int thunderIntensity) {
            this.displayName = displayName;
            this.rainIntensity = rainIntensity;
            this.thunderIntensity = thunderIntensity;
        }

        public String getDisplayName() { return displayName; }
        public int getRainIntensity() { return rainIntensity; }
        public int getThunderIntensity() { return thunderIntensity; }
        
        // Convert to new WeatherSequence.WeatherType
        public WeatherSequence.WeatherType toSequenceWeatherType() {
            switch (this) {
                case CLEAR: return WeatherSequence.WeatherType.CLEAR;
                case LIGHT_RAIN: return WeatherSequence.WeatherType.LIGHT_RAIN;
                case HEAVY_RAIN: return WeatherSequence.WeatherType.HEAVY_RAIN;
                case THUNDERSTORM: return WeatherSequence.WeatherType.THUNDERSTORM;
                case SNOW: return WeatherSequence.WeatherType.SNOW;
                default: return WeatherSequence.WeatherType.CLEAR;
            }
        }
        
        // Convert from new WeatherSequence.WeatherType (for backward compatibility)
        public static WeatherType fromSequenceWeatherType(WeatherSequence.WeatherType sequenceType) {
            switch (sequenceType) {
                case CLEAR: return CLEAR;
                case LIGHT_RAIN: return LIGHT_RAIN;
                case HEAVY_RAIN: return HEAVY_RAIN;
                case THUNDERSTORM: return THUNDERSTORM;
                case SNOW: return SNOW;
                // Handle wind variants by mapping to base types
                case RAINY_WINDY: return LIGHT_RAIN;
                case HEAVY_RAIN_WINDY: return HEAVY_RAIN;
                case THUNDERSTORM_WINDY: return THUNDERSTORM;
                case SUNNY_BREEZY:
                case SUNNY_WINDY:
                // Handle transition types
                case SKY_DARKENING:
                case CLOUD_BUILDUP:
                case DRIZZLE:
                case LIGHT_FLURRIES:
                default: return CLEAR;
            }
        }
    }

    // World weather state - simplified since sequences handle most logic
    public static class WorldWeatherState {
        private WeatherSequence.WeatherType currentWeather;
        private WeatherSequence.WeatherType lastAppliedWeather;
        private boolean weatherLocked;
        private long lockExpirationTime;

        public WorldWeatherState() {
            this.currentWeather = WeatherSequence.WeatherType.CLEAR;
            this.lastAppliedWeather = null;
            this.weatherLocked = false;
            this.lockExpirationTime = 0;
        }

        // Getters and setters
        public WeatherSequence.WeatherType getCurrentWeather() { return currentWeather; }
        public void setCurrentWeather(WeatherSequence.WeatherType weather) { this.currentWeather = weather; }
        public WeatherSequence.WeatherType getLastAppliedWeather() { return lastAppliedWeather; }
        public void setLastAppliedWeather(WeatherSequence.WeatherType weather) { this.lastAppliedWeather = weather; }
        public boolean isWeatherLocked() { return weatherLocked && System.currentTimeMillis() < lockExpirationTime; }
        public void setWeatherLocked(boolean locked, long durationMs) { 
            this.weatherLocked = locked; 
            this.lockExpirationTime = System.currentTimeMillis() + durationMs;
        }
        public void clearWeatherLock() { 
            this.weatherLocked = false; 
            this.lockExpirationTime = 0; 
        }
    }

    private final OrbisClimate plugin;
    private final WeatherSequenceManager sequenceManager;
    private final Map<World, WorldWeatherState> worldWeatherStates = new HashMap<>();

    public WeatherForecast(OrbisClimate plugin) {
        this.plugin = plugin;
        this.sequenceManager = new WeatherSequenceManager(plugin);
    }

    public void checkAndUpdateForecast(World world) {
        WorldWeatherState state = worldWeatherStates.computeIfAbsent(world, k -> new WorldWeatherState());
        
        // Check if weather is manually locked
        if (state.isWeatherLocked()) {
            return;
        }

        // Update sequences first
        sequenceManager.checkAndUpdateSequences(world);
        
        // Get current weather from sequence system
        WeatherSequence.WeatherType currentSequenceWeather = sequenceManager.getCurrentWeather(world);
        
        // Update state if weather changed
        if (!currentSequenceWeather.equals(state.getCurrentWeather())) {
            WeatherSequence.WeatherType previousWeather = state.getCurrentWeather();
            state.setCurrentWeather(currentSequenceWeather);
            
            if (plugin.getConfig().getBoolean("debug.log_weather_transitions", false)) {
                plugin.getLogger().info("Weather sequence change in " + world.getName() + 
                    ": " + previousWeather.getDisplayName() + " -> " + currentSequenceWeather.getDisplayName());
            }
            
            // Notify players
            notifyPlayersOfWeatherTransition(world, previousWeather, currentSequenceWeather);
        }

        // Apply the current sequence weather to the world
        if (!currentSequenceWeather.equals(state.getLastAppliedWeather())) {
            applyWeatherToWorld(world, currentSequenceWeather);
            state.setLastAppliedWeather(currentSequenceWeather);
        }
    }

    private void applyWeatherToWorld(World world, WeatherSequence.WeatherType weather) {
        boolean shouldRain = weather.getRainIntensity() > 0;
        boolean shouldThunder = weather.getThunderIntensity() > 0;

        // For snow, use particle effects only (no vanilla snow placement)
        if (weather == WeatherSequence.WeatherType.SNOW) {
            world.setStorm(false);
            world.setThundering(false);
            world.setWeatherDuration(Integer.MAX_VALUE);
            world.setThunderDuration(0);
        } else {
            world.setStorm(shouldRain);
            world.setThundering(shouldThunder);
            
            if (shouldRain) {
                world.setWeatherDuration(Integer.MAX_VALUE);
            } else {
                world.setWeatherDuration(0);
            }
            
            if (shouldThunder) {
                world.setThunderDuration(Integer.MAX_VALUE);
            } else {
                world.setThunderDuration(0);
            }
        }

        if (plugin.getConfig().getBoolean("debug.log_weather_applications", false)) {
            plugin.getLogger().info("Applied sequence weather " + weather.getDisplayName() + 
                " to " + world.getName() + " - Storm: " + shouldRain + " | Thunder: " + shouldThunder);
        }
    }

    private void notifyPlayersOfWeatherTransition(World world, WeatherSequence.WeatherType from, WeatherSequence.WeatherType to) {
        if (!plugin.getConfig().getBoolean("notifications.weather_transition_notifications", true)) {
            return;
        }
        
        for (Player player : world.getPlayers()) {
            if (player.hasPermission("orbisclimate.notifications")) {
                player.sendMessage("Weather changing: " + 
                    from.getDisplayName() + " -> " + to.getDisplayName());
            }
        }
    }

    // Legacy compatibility methods - convert between old and new systems
    public WeatherType getCurrentWeather(World world) {
        WeatherSequence.WeatherType sequenceWeather = sequenceManager.getCurrentWeather(world);
        return WeatherType.fromSequenceWeatherType(sequenceWeather);
    }

    public WeatherSequence.WeatherType getCurrentSequenceWeather(World world) {
        return sequenceManager.getCurrentWeather(world);
    }

    public WeatherSequence getCurrentSequence(World world) {
        return sequenceManager.getCurrentSequence(world);
    }

    public WeatherSequence.WeatherPhase getCurrentPhase(World world) {
        return sequenceManager.getCurrentPhase(world);
    }

    // Manual weather override (for admins) - now uses sequence system
    public void setWeather(World world, WeatherType weather, int durationMinutes) {
        WorldWeatherState state = worldWeatherStates.computeIfAbsent(world, k -> new WorldWeatherState());
        
        // Convert legacy type to sequence type
        WeatherSequence.WeatherType sequenceWeather = weather.toSequenceWeatherType();
        
        // Force a weather sequence
        sequenceManager.forceWeatherSequence(world, sequenceWeather, durationMinutes);
        
        state.setCurrentWeather(sequenceWeather);
        state.setWeatherLocked(true, durationMinutes * 60L * 1000L);
        state.setLastAppliedWeather(null);
        
        applyWeatherToWorld(world, sequenceWeather);
        state.setLastAppliedWeather(sequenceWeather);
        
        plugin.getLogger().info("Manual weather override: " + world.getName() + 
            " set to " + weather.getDisplayName() + " for " + durationMinutes + " minutes (overriding sequence)");
    }

    public void clearWeatherLock(World world) {
        WorldWeatherState state = worldWeatherStates.get(world);
        if (state != null) {
            state.clearWeatherLock();
            state.setLastAppliedWeather(null);
        }
        
        // Clear forced sequences
        sequenceManager.clearForcedSequences(world);
        
        plugin.getLogger().info("Weather lock cleared for " + world.getName() + " - returning to sequence system");
    }

    // Legacy forecast methods - now generate from sequence data
    public DetailedForecast getForecast(World world) {
        return new DetailedForecast(world, sequenceManager);
    }

    public DailyForecast getDailyForecast(World world) {
        DetailedForecast detailed = getForecast(world);
        return new DailyForecast(detailed);
    }

    // Legacy detailed forecast class - adapts sequence data to old format
    public static class DetailedForecast {
        private final World world;
        private final WeatherSequenceManager sequenceManager;
        private final String forecastId;

        public DetailedForecast(World world, WeatherSequenceManager sequenceManager) {
            this.world = world;
            this.sequenceManager = sequenceManager;
            this.forecastId = "sequence-" + System.currentTimeMillis() / 86400000;
        }

        // Convert sequence data to hourly format for backward compatibility
        public WeatherType getWeatherForHour(int hour) {
            // This is a simplified implementation - in reality you'd need to
            // map the current sequences to specific hours
            WeatherSequence.WeatherType current = sequenceManager.getCurrentWeather(world);
            return WeatherType.fromSequenceWeatherType(current);
        }

        public boolean isTransitionHour(int hour) {
            // Check if current hour has a sequence transition
            WeatherSequence currentSequence = sequenceManager.getCurrentSequence(world);
            if (currentSequence == null) return false;
            
            WeatherSequence.WeatherPhase currentPhase = currentSequence.getCurrentPhase(System.currentTimeMillis());
            return currentPhase != null && (
                currentPhase.getWeatherType() == WeatherSequence.WeatherType.SKY_DARKENING ||
                currentPhase.getWeatherType() == WeatherSequence.WeatherType.CLOUD_BUILDUP
            );
        }

        public String getForecastId() { return forecastId; }

        // Legacy compatibility methods
        public WeatherType getMorningWeather() { return getWeatherForHour(9); }
        public WeatherType getAfternoonWeather() { return getWeatherForHour(15); }
        public WeatherType getEveningWeather() { return getWeatherForHour(21); }
        public WeatherType getNightWeather() { return getWeatherForHour(3); }
        public WeatherType getCurrentWeather(int hour) { return getWeatherForHour(hour); }

        // RealisticSeasons integration
        public me.casperge.realisticseasons.calendar.Date getDate() {
            if (sequenceManager.isRealisticSeasonsEnabled()) {
                try {
                    return me.casperge.realisticseasons.api.SeasonsAPI.getInstance().getDate(world);
                } catch (Exception e) {
                    return null;
                }
            }
            return null;
        }

        public me.casperge.realisticseasons.season.Season getSeason() {
            if (sequenceManager.isRealisticSeasonsEnabled()) {
                try {
                    return me.casperge.realisticseasons.api.SeasonsAPI.getInstance().getSeason(world);
                } catch (Exception e) {
                    return null;
                }
            }
            return null;
        }
    }

    // Legacy daily forecast wrapper
    public static class DailyForecast {
        private final DetailedForecast detailed;
        
        public DailyForecast(DetailedForecast detailed) {
            this.detailed = detailed;
        }
        
        public WeatherType getMorningWeather() { return detailed.getMorningWeather(); }
        public WeatherType getAfternoonWeather() { return detailed.getAfternoonWeather(); }
        public WeatherType getEveningWeather() { return detailed.getEveningWeather(); }
        public WeatherType getNightWeather() { return detailed.getNightWeather(); }
        public me.casperge.realisticseasons.calendar.Date getDate() { return detailed.getDate(); }
        public me.casperge.realisticseasons.season.Season getSeason() { return detailed.getSeason(); }
        public WeatherType getCurrentWeather(int hour) { return detailed.getCurrentWeather(hour); }
    }

    // Legacy methods for backward compatibility
    public void regenerateForecast(World world) {
        sequenceManager.checkAndUpdateSequences(world);
        WorldWeatherState state = worldWeatherStates.get(world);
        if (state != null) {
            state.setLastAppliedWeather(null);
        }
        plugin.getLogger().info("Regenerated weather sequences for " + world.getName() + " (forced)");
    }

    public boolean isTransitionHour(World world) {
        WeatherSequence currentSequence = sequenceManager.getCurrentSequence(world);
        if (currentSequence == null) return false;
        
        WeatherSequence.WeatherPhase currentPhase = currentSequence.getCurrentPhase(System.currentTimeMillis());
        return currentPhase != null && (
            currentPhase.getWeatherType() == WeatherSequence.WeatherType.SKY_DARKENING ||
            currentPhase.getWeatherType() == WeatherSequence.WeatherType.CLOUD_BUILDUP
        );
    }

    public WeatherType getUpcomingWeather(World world, int hoursAhead) {
        // Simplified implementation - would need proper sequence lookahead
        return getCurrentWeather(world);
    }

    public int getNextTransitionHour(World world) {
        // Simplified implementation - would need proper sequence analysis
        return -1;
    }

    public WeatherType getNextTransitionWeather(World world) {
        // Simplified implementation - would need proper sequence analysis
        return null;
    }

    public int getHoursUntilNextTransition(World world) {
        // Simplified implementation - would need proper sequence analysis
        return -1;
    }

    public int getCurrentHour(World world) {
        if (sequenceManager.isRealisticSeasonsEnabled()) {
            try {
                return me.casperge.realisticseasons.api.SeasonsAPI.getInstance().getHours(world);
            } catch (Exception e) {
                // Fall back to vanilla time
                long timeOfDay = world.getTime() % 24000;
                return (int) ((timeOfDay + 6000) / 1000) % 24;
            }
        } else {
            long timeOfDay = world.getTime() % 24000;
            return (int) ((timeOfDay + 6000) / 1000) % 24;
        }
    }

    // Integration getters
    public boolean isRealisticSeasonsEnabled() {
        return sequenceManager.isRealisticSeasonsEnabled();
    }

    public me.casperge.realisticseasons.season.Season getCurrentSeason(World world) {
        if (sequenceManager.isRealisticSeasonsEnabled()) {
            try {
                return me.casperge.realisticseasons.api.SeasonsAPI.getInstance().getSeason(world);
            } catch (Exception e) {
                return null;
            }
        }
        return null;
    }

    public me.casperge.realisticseasons.calendar.Date getCurrentDate(World world) {
        if (sequenceManager.isRealisticSeasonsEnabled()) {
            try {
                return me.casperge.realisticseasons.api.SeasonsAPI.getInstance().getDate(world);
            } catch (Exception e) {
                return null;
            }
        }
        return null;
    }

    // Debug and monitoring
    public String getDetailedWeatherInfo(World world) {
        WeatherSequence currentSequence = sequenceManager.getCurrentSequence(world);
        WeatherSequence.WeatherPhase currentPhase = sequenceManager.getCurrentPhase(world);
        WorldWeatherState state = worldWeatherStates.get(world);
        
        StringBuilder info = new StringBuilder();
        info.append("=== Weather Sequence Debug for ").append(world.getName()).append(" ===\n");
        
        if (currentSequence != null) {
            info.append("Current Sequence: ").append(currentSequence.getDescription()).append("\n");
            if (currentPhase != null) {
                info.append("Current Phase: ").append(currentPhase.getWeatherType().getDisplayName()).append("\n");
                info.append("Phase Progress: ").append(String.format("%.1f%%", currentPhase.getProgressPercent(System.currentTimeMillis()) * 100)).append("\n");
            }
            info.append("Sequence Progress: ").append(String.format("%.1f%%", currentSequence.getSequenceProgress(System.currentTimeMillis()) * 100)).append("\n");
        } else {
            info.append("No active sequence\n");
        }
        
        if (state != null) {
            info.append("Weather Locked: ").append(state.isWeatherLocked()).append("\n");
            info.append("Current Weather: ").append(state.getCurrentWeather().getDisplayName()).append("\n");
            info.append("Last Applied: ").append(state.getLastAppliedWeather() != null ? 
                state.getLastAppliedWeather().getDisplayName() : "None").append("\n");
        }
        
        return info.toString();
    }

    // Get sequence manager for admin commands
    public WeatherSequenceManager getSequenceManager() {
        return sequenceManager;
    }
    
    public void shutdown() {
        worldWeatherStates.clear();
        if (sequenceManager != null) {
            sequenceManager.shutdown();
        }
        
        if (plugin.getConfig().getBoolean("weather_control.restore_vanilla_on_shutdown", true)) {
            for (World world : Bukkit.getWorlds()) {
                world.setWeatherDuration(0);
                world.setThunderDuration(0);
            }
        }
    }
}