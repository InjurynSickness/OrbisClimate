package com.orbismc.orbisClimate;

import me.casperge.realisticseasons.api.SeasonsAPI;
import me.casperge.realisticseasons.calendar.Date;
import me.casperge.realisticseasons.season.Season;
import org.bukkit.Bukkit;
import org.bukkit.World;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages weather sequences for worlds - replaces the old hourly forecast system
 */
public class WeatherSequenceManager {
    
    private final OrbisClimate plugin;
    private final Random random;
    private SeasonsAPI seasonsAPI;
    private boolean realisticSeasonsEnabled = false;
    
    // World sequence data
    private final Map<World, List<WeatherSequence>> worldSequences = new ConcurrentHashMap<>();
    private final Map<World, String> worldSequenceIds = new ConcurrentHashMap<>();
    
    public WeatherSequenceManager(OrbisClimate plugin) {
        this.plugin = plugin;
        this.random = new Random();
        
        // Check if RealisticSeasons is available
        if (Bukkit.getPluginManager().getPlugin("RealisticSeasons") != null) {
            try {
                seasonsAPI = SeasonsAPI.getInstance();
                realisticSeasonsEnabled = true;
                plugin.getLogger().info("RealisticSeasons integration enabled for weather sequences!");
            } catch (Exception e) {
                plugin.getLogger().warning("RealisticSeasons is installed but API is not available: " + e.getMessage());
                realisticSeasonsEnabled = false;
            }
        } else {
            plugin.getLogger().info("RealisticSeasons not found, using vanilla time system for sequences");
            realisticSeasonsEnabled = false;
        }
    }
    
    /**
     * Get current weather for a world based on active sequence
     */
    public WeatherSequence.WeatherType getCurrentWeather(World world) {
        long currentTime = System.currentTimeMillis();
        List<WeatherSequence> sequences = worldSequences.get(world);
        
        if (sequences == null || sequences.isEmpty()) {
            generateSequencesForWorld(world);
            sequences = worldSequences.get(world);
        }
        
        // Find active sequence
        for (WeatherSequence sequence : sequences) {
            if (sequence.isActive(currentTime)) {
                return sequence.getCurrentWeather(currentTime);
            }
        }
        
        return WeatherSequence.WeatherType.CLEAR;
    }
    
    /**
     * Get current active sequence for a world
     */
    public WeatherSequence getCurrentSequence(World world) {
        long currentTime = System.currentTimeMillis();
        List<WeatherSequence> sequences = worldSequences.get(world);
        
        if (sequences == null || sequences.isEmpty()) {
            generateSequencesForWorld(world);
            sequences = worldSequences.get(world);
        }
        
        for (WeatherSequence sequence : sequences) {
            if (sequence.isActive(currentTime)) {
                return sequence;
            }
        }
        
        return null;
    }
    
    /**
     * Get current phase within active sequence
     */
    public WeatherSequence.WeatherPhase getCurrentPhase(World world) {
        WeatherSequence currentSequence = getCurrentSequence(world);
        if (currentSequence == null) return null;
        
        return currentSequence.getCurrentPhase(System.currentTimeMillis());
    }
    
    /**
     * Check if sequences need regeneration and update if needed
     */
    public void checkAndUpdateSequences(World world) {
        String currentSequenceId = generateSequenceId(world);
        String worldSequenceId = worldSequenceIds.get(world);
        
        if (!currentSequenceId.equals(worldSequenceId)) {
            generateSequencesForWorld(world);
            worldSequenceIds.put(world, currentSequenceId);
            
            if (plugin.getConfig().getBoolean("debug.log_sequence_generation", false)) {
                plugin.getLogger().info("Generated new weather sequences for " + world.getName() + " (" + currentSequenceId + ")");
            }
        }
    }
    
    /**
     * Generate weather sequences for a world (24-hour period)
     */
    private void generateSequencesForWorld(World world) {
        List<WeatherSequence> sequences = new ArrayList<>();
        Season season = getCurrentSeason(world);
        
        // Start at beginning of day
        long dayStartTime = getDayStartTime(world);
        long currentTime = dayStartTime;
        long dayEndTime = dayStartTime + (24 * 60 * 60 * 1000L); // 24 hours
        
        // Generate sequences to fill the day
        while (currentTime < dayEndTime) {
            WeatherSequence sequence = generateRandomSequence(currentTime, season, dayEndTime);
            sequences.add(sequence);
            currentTime = sequence.getSequenceEndTime();
            
            // Add clear periods between weather events
            long clearDuration = generateClearPeriodDuration(season);
            if (currentTime + clearDuration < dayEndTime) {
                WeatherSequence clearSequence = new WeatherSequence.Builder(currentTime)
                    .mainEvent((int)(clearDuration / 60000), WeatherSequence.WeatherType.CLEAR)
                    .build();
                sequences.add(clearSequence);
                currentTime += clearDuration;
            }
        }
        
        worldSequences.put(world, sequences);
        
        if (plugin.getConfig().getBoolean("debug.log_sequence_details", false)) {
            logGeneratedSequences(world, sequences);
        }
    }
    
    /**
     * Generate a random weather sequence based on season
     */
    private WeatherSequence generateRandomSequence(long startTime, Season season, long dayEndTime) {
        WeatherSequence.WeatherType mainWeather = selectMainWeatherType(season);
        int mainDuration = generateMainDuration(mainWeather, season);
        
        // Ensure we don't exceed day end
        long maxRemainingTime = (dayEndTime - startTime) / (60 * 1000L); // Convert to minutes
        if (mainDuration > maxRemainingTime - 60) { // Leave room for wind-down
            mainDuration = (int)Math.max(30, maxRemainingTime - 60);
        }
        
        WeatherSequence.Builder builder = new WeatherSequence.Builder(startTime);
        
        // Add build-up for significant weather events
        if (needsBuildup(mainWeather)) {
            int buildupDuration = generateBuildupDuration(mainWeather);
            WeatherSequence.WeatherType buildupType = getBuildupWeatherType(mainWeather);
            builder.buildup(buildupDuration, buildupType);
        }
        
        // Main event
        builder.mainEvent(mainDuration, mainWeather);
        
        // Add wind-down for significant weather events
        if (needsWindDown(mainWeather)) {
            int windDownDuration = generateWindDownDuration(mainWeather);
            WeatherSequence.WeatherType windDownType = getWindDownWeatherType(mainWeather);
            builder.windDown(windDownDuration, windDownType);
        }
        
        return builder.build();
    }
    
    /**
     * Select main weather type based on season probabilities
     */
    private WeatherSequence.WeatherType selectMainWeatherType(Season season) {
        double roll = random.nextDouble() * 100.0;
        double cumulative = 0.0;
        
        Map<WeatherSequence.WeatherType, Double> probabilities = getWeatherProbabilities(season);
        
        for (Map.Entry<WeatherSequence.WeatherType, Double> entry : probabilities.entrySet()) {
            cumulative += entry.getValue();
            if (roll < cumulative) {
                return entry.getKey();
            }
        }
        
        return WeatherSequence.WeatherType.CLEAR;
    }
    
    /**
     * Get weather probabilities by season
     */
    private Map<WeatherSequence.WeatherType, Double> getWeatherProbabilities(Season season) {
        Map<WeatherSequence.WeatherType, Double> probabilities = new HashMap<>();
        
        if (season == null) {
            // Default probabilities (no RealisticSeasons)
            probabilities.put(WeatherSequence.WeatherType.CLEAR, 40.0);
            probabilities.put(WeatherSequence.WeatherType.SUNNY_BREEZY, 15.0);
            probabilities.put(WeatherSequence.WeatherType.LIGHT_RAIN, 20.0);
            probabilities.put(WeatherSequence.WeatherType.HEAVY_RAIN, 10.0);
            probabilities.put(WeatherSequence.WeatherType.RAINY_WINDY, 8.0);
            probabilities.put(WeatherSequence.WeatherType.THUNDERSTORM, 5.0);
            probabilities.put(WeatherSequence.WeatherType.THUNDERSTORM_WINDY, 2.0);
        } else {
            switch (season) {
                case SPRING:
                    probabilities.put(WeatherSequence.WeatherType.CLEAR, 35.0);
                    probabilities.put(WeatherSequence.WeatherType.SUNNY_BREEZY, 20.0);
                    probabilities.put(WeatherSequence.WeatherType.LIGHT_RAIN, 25.0);
                    probabilities.put(WeatherSequence.WeatherType.HEAVY_RAIN, 10.0);
                    probabilities.put(WeatherSequence.WeatherType.RAINY_WINDY, 6.0);
                    probabilities.put(WeatherSequence.WeatherType.THUNDERSTORM, 3.0);
                    probabilities.put(WeatherSequence.WeatherType.THUNDERSTORM_WINDY, 1.0);
                    break;
                    
                case SUMMER:
                    probabilities.put(WeatherSequence.WeatherType.CLEAR, 50.0);
                    probabilities.put(WeatherSequence.WeatherType.SUNNY_BREEZY, 25.0);
                    probabilities.put(WeatherSequence.WeatherType.SUNNY_WINDY, 10.0);
                    probabilities.put(WeatherSequence.WeatherType.LIGHT_RAIN, 8.0);
                    probabilities.put(WeatherSequence.WeatherType.THUNDERSTORM, 5.0);
                    probabilities.put(WeatherSequence.WeatherType.THUNDERSTORM_WINDY, 2.0);
                    break;
                    
                case FALL:
                    probabilities.put(WeatherSequence.WeatherType.CLEAR, 30.0);
                    probabilities.put(WeatherSequence.WeatherType.SUNNY_BREEZY, 15.0);
                    probabilities.put(WeatherSequence.WeatherType.LIGHT_RAIN, 25.0);
                    probabilities.put(WeatherSequence.WeatherType.HEAVY_RAIN, 15.0);
                    probabilities.put(WeatherSequence.WeatherType.RAINY_WINDY, 10.0);
                    probabilities.put(WeatherSequence.WeatherType.HEAVY_RAIN_WINDY, 3.0);
                    probabilities.put(WeatherSequence.WeatherType.THUNDERSTORM, 2.0);
                    break;
                    
                case WINTER:
                    probabilities.put(WeatherSequence.WeatherType.CLEAR, 25.0);
                    probabilities.put(WeatherSequence.WeatherType.SUNNY_BREEZY, 10.0);
                    probabilities.put(WeatherSequence.WeatherType.SNOW, 40.0);
                    probabilities.put(WeatherSequence.WeatherType.LIGHT_RAIN, 15.0);
                    probabilities.put(WeatherSequence.WeatherType.HEAVY_RAIN, 5.0);
                    probabilities.put(WeatherSequence.WeatherType.RAINY_WINDY, 3.0);
                    probabilities.put(WeatherSequence.WeatherType.HEAVY_RAIN_WINDY, 2.0);
                    break;
            }
        }
        
        return probabilities;
    }
    
    /**
     * Generate main event duration based on weather type
     */
    private int generateMainDuration(WeatherSequence.WeatherType weatherType, Season season) {
        int baseMin, baseMax;
        
        switch (weatherType) {
            case LIGHT_RAIN:
            case RAINY_WINDY:
                baseMin = 60; baseMax = 240; // 1-4 hours
                break;
            case HEAVY_RAIN:
            case HEAVY_RAIN_WINDY:
                baseMin = 90; baseMax = 180; // 1.5-3 hours
                break;
            case THUNDERSTORM:
            case THUNDERSTORM_WINDY:
                baseMin = 45; baseMax = 120; // 45min-2 hours
                break;
            case SNOW:
                baseMin = 120; baseMax = 360; // 2-6 hours
                break;
            case SUNNY_BREEZY:
            case SUNNY_WINDY:
                baseMin = 60; baseMax = 300; // 1-5 hours
                break;
            default:
                baseMin = 90; baseMax = 180;
                break;
        }
        
        return baseMin + random.nextInt(baseMax - baseMin + 1);
    }
    
    /**
     * Generate clear period duration between weather events
     */
    private long generateClearPeriodDuration(Season season) {
        int minMinutes = 60;  // 1 hour minimum
        int maxMinutes = 240; // 4 hours maximum
        
        int duration = minMinutes + random.nextInt(maxMinutes - minMinutes + 1);
        return duration * 60L * 1000L; // Convert to milliseconds
    }
    
    // Helper methods for build-up and wind-down
    private boolean needsBuildup(WeatherSequence.WeatherType weatherType) {
        return weatherType != WeatherSequence.WeatherType.CLEAR && 
               weatherType != WeatherSequence.WeatherType.SUNNY_BREEZY &&
               weatherType != WeatherSequence.WeatherType.SUNNY_WINDY;
    }
    
    private boolean needsWindDown(WeatherSequence.WeatherType weatherType) {
        return weatherType.getRainIntensity() > 0 || weatherType == WeatherSequence.WeatherType.SNOW;
    }
    
    private int generateBuildupDuration(WeatherSequence.WeatherType mainWeather) {
        if (mainWeather.getThunderIntensity() > 0) {
            return 30 + random.nextInt(31); // 30-60 minutes for storms
        }
        return 15 + random.nextInt(31); // 15-45 minutes for other weather
    }
    
    private int generateWindDownDuration(WeatherSequence.WeatherType mainWeather) {
        if (mainWeather.getThunderIntensity() > 0) {
            return 30 + random.nextInt(31); // 30-60 minutes for storms
        }
        return 15 + random.nextInt(31); // 15-45 minutes for other weather
    }
    
    private WeatherSequence.WeatherType getBuildupWeatherType(WeatherSequence.WeatherType mainWeather) {
        if (mainWeather.getRainIntensity() > 0 || mainWeather.getThunderIntensity() > 0) {
            return WeatherSequence.WeatherType.SKY_DARKENING;
        }
        if (mainWeather == WeatherSequence.WeatherType.SNOW) {
            return WeatherSequence.WeatherType.CLOUD_BUILDUP;
        }
        return WeatherSequence.WeatherType.SKY_DARKENING;
    }
    
    private WeatherSequence.WeatherType getWindDownWeatherType(WeatherSequence.WeatherType mainWeather) {
        if (mainWeather == WeatherSequence.WeatherType.SNOW) {
            return WeatherSequence.WeatherType.LIGHT_FLURRIES;
        }
        return WeatherSequence.WeatherType.DRIZZLE;
    }
    
    // Utility methods
    private String generateSequenceId(World world) {
        if (realisticSeasonsEnabled) {
            Date date = seasonsAPI.getDate(world);
            return date.getYear() + "-" + date.getMonth() + "-" + date.getDay();
        } else {
            long currentDay = world.getFullTime() / 24000;
            return "vanilla-" + currentDay;
        }
    }
    
    private long getDayStartTime(World world) {
        // For simplicity, use current time as day start
        // In a real implementation, you'd want to align with actual day boundaries
        return System.currentTimeMillis();
    }
    
    private Season getCurrentSeason(World world) {
        if (realisticSeasonsEnabled) {
            return seasonsAPI.getSeason(world);
        }
        return null;
    }
    
    private void logGeneratedSequences(World world, List<WeatherSequence> sequences) {
        plugin.getLogger().info("Generated sequences for " + world.getName() + ":");
        for (int i = 0; i < sequences.size(); i++) {
            WeatherSequence seq = sequences.get(i);
            plugin.getLogger().info("  " + (i + 1) + ". " + seq.getDescription());
        }
    }
    
    // Public getters
    public List<WeatherSequence> getAllSequences(World world) {
        return worldSequences.getOrDefault(world, new ArrayList<>());
    }
    
    public boolean isRealisticSeasonsEnabled() {
        return realisticSeasonsEnabled;
    }
    
    // Manual sequence override (for admin commands)
    public void forceWeatherSequence(World world, WeatherSequence.WeatherType weatherType, int durationMinutes) {
        List<WeatherSequence> sequences = new ArrayList<>();
        long startTime = System.currentTimeMillis();
        
        WeatherSequence forcedSequence = new WeatherSequence.Builder(startTime)
            .mainEvent(durationMinutes, weatherType)
            .build();
        
        sequences.add(forcedSequence);
        worldSequences.put(world, sequences);
        
        plugin.getLogger().info("Forced weather sequence: " + weatherType.getDisplayName() + 
            " for " + durationMinutes + " minutes in " + world.getName());
    }
    
    public void clearForcedSequences(World world) {
        worldSequenceIds.remove(world);
        generateSequencesForWorld(world);
        plugin.getLogger().info("Cleared forced sequences for " + world.getName() + " - returning to natural generation");
    }
    
    // Shutdown
    public void shutdown() {
        worldSequences.clear();
        worldSequenceIds.clear();
    }
}