package com.orbismc.orbisClimate;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;

/**
 * Updated WeatherProgressionManager that works WITH the WeatherSequence system
 * Adds visual enhancements based on sequence phases
 */
public class WeatherProgressionManager {

    public enum WeatherProgression {
        CLEAR,
        PRE_STORM,      // Build-up phases from sequences
        ACTIVE_WEATHER, // Main weather events
        WIND_DOWN       // Wind-down phases from sequences
    }

    public static class WorldProgressionData {
        private WeatherProgression currentProgression;
        private WeatherSequence.WeatherType lastKnownWeather;
        private WeatherSequence.WeatherPhase lastKnownPhase;
        private long progressionStartTime;
        private long nextEffectCheck;
        private int lightningWarningCount;
        private long lastLightningWarning;

        public WorldProgressionData() {
            this.currentProgression = WeatherProgression.CLEAR;
            this.lastKnownWeather = WeatherSequence.WeatherType.CLEAR;
            this.lastKnownPhase = null;
            this.progressionStartTime = System.currentTimeMillis();
            this.nextEffectCheck = 0;
            this.lightningWarningCount = 0;
            this.lastLightningWarning = 0;
        }

        // Getters and setters
        public WeatherProgression getCurrentProgression() { return currentProgression; }
        public void setCurrentProgression(WeatherProgression progression) { this.currentProgression = progression; }
        public WeatherSequence.WeatherType getLastKnownWeather() { return lastKnownWeather; }
        public void setLastKnownWeather(WeatherSequence.WeatherType weather) { this.lastKnownWeather = weather; }
        public WeatherSequence.WeatherPhase getLastKnownPhase() { return lastKnownPhase; }
        public void setLastKnownPhase(WeatherSequence.WeatherPhase phase) { this.lastKnownPhase = phase; }
        public long getProgressionStartTime() { return progressionStartTime; }
        public void setProgressionStartTime(long time) { this.progressionStartTime = time; }
        public long getNextEffectCheck() { return nextEffectCheck; }
        public void setNextEffectCheck(long time) { this.nextEffectCheck = time; }
        public int getLightningWarningCount() { return lightningWarningCount; }
        public void setLightningWarningCount(int count) { this.lightningWarningCount = count; }
        public long getLastLightningWarning() { return lastLightningWarning; }
        public void setLastLightningWarning(long time) { this.lastLightningWarning = time; }
    }

    private final OrbisClimate plugin;
    private final WeatherForecast weatherForecast;
    private final Random random;

    // Configuration
    private boolean progressiveWeatherEnabled;
    private boolean lightningWarningsEnabled;
    private int lightningWarningIntervalSeconds;

    // Runtime data
    private final Map<World, WorldProgressionData> worldProgressionData = new HashMap<>();
    private BukkitTask progressionTask;

    public WeatherProgressionManager(OrbisClimate plugin, WeatherForecast weatherForecast) {
        this.plugin = plugin;
        this.weatherForecast = weatherForecast;
        this.random = new Random();

        loadConfiguration();
        initializeWorldData();
        startProgressionTask();
    }

    private void loadConfiguration() {
        progressiveWeatherEnabled = plugin.getConfig().getBoolean("weather_progression.enabled", true);
        lightningWarningsEnabled = plugin.getConfig().getBoolean("weather_progression.pre_storm_effects.lightning_warnings.enabled", true);
        lightningWarningIntervalSeconds = plugin.getConfig().getInt("weather_progression.pre_storm_effects.lightning_warnings.interval_seconds", 45);
    }

    private void initializeWorldData() {
        for (World world : Bukkit.getWorlds()) {
            worldProgressionData.put(world, new WorldProgressionData());
        }
    }

    private void startProgressionTask() {
        if (!progressiveWeatherEnabled) return;

        progressionTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (World world : Bukkit.getWorlds()) {
                updateWeatherProgression(world);
                processProgressionEffects(world);
            }
        }, 0L, 40L); // Update every 2 seconds
    }

    /**
     * Main progression update based on WeatherSequence phases
     */
    private void updateWeatherProgression(World world) {
        WorldProgressionData data = worldProgressionData.get(world);
        if (data == null) return;

        // Get current sequence data
        WeatherSequence currentSequence = weatherForecast.getCurrentSequence(world);
        WeatherSequence.WeatherPhase currentPhase = weatherForecast.getCurrentPhase(world);
        WeatherSequence.WeatherType currentWeather = weatherForecast.getCurrentSequenceWeather(world);

        // Check if phase changed
        boolean phaseChanged = !Objects.equals(currentPhase, data.getLastKnownPhase());
        
        if (phaseChanged) {
            handlePhaseChange(world, data, data.getLastKnownPhase(), currentPhase);
            data.setLastKnownPhase(currentPhase);
        }

        // Update progression based on current phase
        if (currentPhase != null) {
            WeatherProgression newProgression = determineProgressionFromPhase(currentPhase);
            if (newProgression != data.getCurrentProgression()) {
                data.setCurrentProgression(newProgression);
                data.setProgressionStartTime(System.currentTimeMillis());
            }
        } else {
            data.setCurrentProgression(WeatherProgression.CLEAR);
        }

        // Update tracking
        data.setLastKnownWeather(currentWeather);
    }

    /**
     * Handle when weather sequence phase changes
     */
    private void handlePhaseChange(World world, WorldProgressionData data, 
                                 WeatherSequence.WeatherPhase oldPhase, WeatherSequence.WeatherPhase newPhase) {
        
        if (newPhase == null) return;
        
        WeatherSequence.WeatherType newWeatherType = newPhase.getWeatherType();
        
        // Reset lightning warnings for storm buildup phases
        if (isStormBuildupPhase(newWeatherType) && lightningWarningsEnabled) {
            data.setLightningWarningCount(0);
            data.setLastLightningWarning(System.currentTimeMillis());
        }

        // Notify players of significant phase changes
        if (isSignificantPhaseChange(oldPhase, newPhase)) {
            notifyPlayersOfPhaseChange(world, oldPhase, newPhase);
        }
    }

    /**
     * Determine progression stage from weather sequence phase
     */
    private WeatherProgression determineProgressionFromPhase(WeatherSequence.WeatherPhase phase) {
        WeatherSequence.WeatherType weatherType = phase.getWeatherType();
        
        // Check if it's a buildup phase
        if (weatherType == WeatherSequence.WeatherType.SKY_DARKENING ||
            weatherType == WeatherSequence.WeatherType.CLOUD_BUILDUP) {
            return WeatherProgression.PRE_STORM;
        }
        
        // Check if it's a wind-down phase
        if (weatherType == WeatherSequence.WeatherType.DRIZZLE ||
            weatherType == WeatherSequence.WeatherType.LIGHT_FLURRIES) {
            return WeatherProgression.WIND_DOWN;
        }
        
        // Check if it's clear weather
        if (weatherType == WeatherSequence.WeatherType.CLEAR ||
            weatherType == WeatherSequence.WeatherType.SUNNY_BREEZY ||
            weatherType == WeatherSequence.WeatherType.SUNNY_WINDY) {
            return WeatherProgression.CLEAR;
        }
        
        // Otherwise it's active weather
        return WeatherProgression.ACTIVE_WEATHER;
    }

    /**
     * Process ongoing effects for current progression
     */
    private void processProgressionEffects(World world) {
        WorldProgressionData data = worldProgressionData.get(world);
        if (data == null) return;

        long currentTime = System.currentTimeMillis();
        
        // Check if it's time for effects
        if (currentTime < data.getNextEffectCheck()) {
            return;
        }

        WeatherProgression progression = data.getCurrentProgression();

        switch (progression) {
            case PRE_STORM:
                processPreStormEffects(world, data, currentTime);
                break;
            case ACTIVE_WEATHER:
                processActiveWeatherEffects(world, data, currentTime);
                break;
            case WIND_DOWN:
                processWindDownEffects(world, data, currentTime);
                break;
        }
        
        // Schedule next effect check
        data.setNextEffectCheck(currentTime + 5000); // Check every 5 seconds
    }

    /**
     * Process pre-storm effects during buildup phases
     */
    private void processPreStormEffects(World world, WorldProgressionData data, long currentTime) {
        WeatherSequence.WeatherPhase currentPhase = weatherForecast.getCurrentPhase(world);
        if (currentPhase == null) return;

        // Lightning warnings for storm buildup
        if (lightningWarningsEnabled && 
            isStormBuildupPhase(currentPhase.getWeatherType()) &&
            currentTime - data.getLastLightningWarning() > (lightningWarningIntervalSeconds * 1000)) {

            createLightningWarning(world);
            data.setLastLightningWarning(currentTime);
            data.setLightningWarningCount(data.getLightningWarningCount() + 1);
        }

        // Cloud buildup effects
        if (currentPhase.getWeatherType() == WeatherSequence.WeatherType.CLOUD_BUILDUP) {
            if (random.nextInt(100) == 0) { // 1% chance per check
                createCloudBuildupEffects(world);
            }
        }

        // Sky darkening effects
        if (currentPhase.getWeatherType() == WeatherSequence.WeatherType.SKY_DARKENING) {
            if (random.nextInt(150) == 0) { // Slightly less frequent
                createSkyDarkeningEffects(world);
            }
        }
    }

    /**
     * Process active weather effects
     */
    private void processActiveWeatherEffects(World world, WorldProgressionData data, long currentTime) {
        WeatherSequence.WeatherPhase currentPhase = weatherForecast.getCurrentPhase(world);
        if (currentPhase == null) return;

        WeatherSequence.WeatherType weatherType = currentPhase.getWeatherType();

        // Enhanced lightning for thunderstorms
        if (weatherType == WeatherSequence.WeatherType.THUNDERSTORM ||
            weatherType == WeatherSequence.WeatherType.THUNDERSTORM_WINDY) {
            if (random.nextInt(300) == 0) { // Every ~15 seconds on average
                createEnhancedLightningEffects(world);
            }
        }
    }

    /**
     * Process wind-down effects during clearing phases
     */
    private void processWindDownEffects(World world, WorldProgressionData data, long currentTime) {
        // Simple clearing effects
        if (random.nextInt(200) == 0) { // Every ~10 seconds on average
            createClearingEffects(world);
        }
    }

    // Helper methods
    private boolean isStormBuildupPhase(WeatherSequence.WeatherType weatherType) {
        return weatherType == WeatherSequence.WeatherType.SKY_DARKENING;
    }

    private boolean isSignificantPhaseChange(WeatherSequence.WeatherPhase oldPhase, WeatherSequence.WeatherPhase newPhase) {
        if (oldPhase == null) return true;
        
        // Consider buildup -> main event as significant
        boolean oldWasBuildup = oldPhase.getWeatherType() == WeatherSequence.WeatherType.SKY_DARKENING ||
                               oldPhase.getWeatherType() == WeatherSequence.WeatherType.CLOUD_BUILDUP;
        boolean newIsMain = newPhase.getWeatherType().getRainIntensity() > 0 ||
                           newPhase.getWeatherType().getThunderIntensity() > 0 ||
                           newPhase.getWeatherType() == WeatherSequence.WeatherType.SNOW;
        
        return oldWasBuildup && newIsMain;
    }

    // Notification methods
    private void notifyPlayersOfPhaseChange(World world, WeatherSequence.WeatherPhase oldPhase, WeatherSequence.WeatherPhase newPhase) {
        if (!plugin.getConfig().getBoolean("notifications.weather_progression.transition_notifications", true)) {
            return;
        }
        
        String oldName = oldPhase != null ? oldPhase.getWeatherType().getDisplayName() : "Clear";
        String newName = newPhase.getWeatherType().getDisplayName();
        
        for (Player player : world.getPlayers()) {
            if (player.hasPermission("orbisclimate.notifications")) {
                player.sendMessage("Weather phase changing: " + 
                    oldName + " -> " + newName);
            }
        }
    }

    // Effect methods - simplified and focused
    private void createLightningWarning(World world) {
        for (Player player : world.getPlayers()) {
            if (!plugin.isPlayerParticlesEnabled(player)) continue;
            
            Location loc = player.getLocation();

            // Create distant lightning flash
            for (int i = 0; i < 3; i++) {
                Location lightningLoc = loc.clone().add(
                        (random.nextDouble() - 0.5) * 50, // Distance
                        20 + random.nextDouble() * 15,     // Height
                        (random.nextDouble() - 0.5) * 50
                );

                // Simple white flash particles
                player.spawnParticle(Particle.FLASH, lightningLoc, 1,
                        0, 0, 0, 0);
            }

            // Warning message occasionally
            if (player.hasPermission("orbisclimate.notifications") && random.nextInt(3) == 0) {
                player.sendMessage("Lightning flickers in the distance...");
            }
        }
    }

    private void createCloudBuildupEffects(World world) {
        for (Player player : world.getPlayers()) {
            if (!plugin.isPlayerParticlesEnabled(player)) continue;
            
            Location loc = player.getLocation().add(0, 20, 0);

            // Cloud particles gathering
            for (int i = 0; i < 8; i++) {
                Location cloudLoc = loc.clone().add(
                        (random.nextDouble() - 0.5) * 25,
                        random.nextDouble() * 8,
                        (random.nextDouble() - 0.5) * 25
                );

                // Gray cloud particles
                player.spawnParticle(Particle.LARGE_SMOKE, cloudLoc, 1,
                        0.3, 0.1, 0.3, 0);
            }
        }
    }

    private void createSkyDarkeningEffects(World world) {
        for (Player player : world.getPlayers()) {
            if (!plugin.isPlayerParticlesEnabled(player)) continue;
            
            Location loc = player.getLocation().add(0, 25, 0);

            // Darker cloud particles
            for (int i = 0; i < 5; i++) {
                Location cloudLoc = loc.clone().add(
                        (random.nextDouble() - 0.5) * 30,
                        random.nextDouble() * 10,
                        (random.nextDouble() - 0.5) * 30
                );

                // Dark smoke particles
                player.spawnParticle(Particle.LARGE_SMOKE, cloudLoc, 1,
                        0.4, 0.1, 0.4, 0);
            }
        }
    }

    private void createEnhancedLightningEffects(World world) {
        for (Player player : world.getPlayers()) {
            if (!plugin.isPlayerParticlesEnabled(player)) continue;
            if (random.nextInt(3) != 0) continue; // Not every player every time

            Location loc = player.getLocation();
            Location lightningLoc = loc.clone().add(
                    (random.nextDouble() - 0.5) * 40,
                    15 + random.nextDouble() * 20,
                    (random.nextDouble() - 0.5) * 40
            );

            // Bright lightning flash
            player.spawnParticle(Particle.ELECTRIC_SPARK, lightningLoc, 20,
                    2, 4, 2, 0.2);
            player.spawnParticle(Particle.FLASH, lightningLoc, 1,
                    0, 0, 0, 0);
        }
    }

    private void createClearingEffects(World world) {
        for (Player player : world.getPlayers()) {
            if (!plugin.isPlayerParticlesEnabled(player)) continue;
            
            Location loc = player.getLocation().add(0, 15, 0);

            // Light clearing particles
            for (int i = 0; i < 3; i++) {
                Location clearLoc = loc.clone().add(
                        (random.nextDouble() - 0.5) * 20,
                        random.nextDouble() * 5,
                        (random.nextDouble() - 0.5) * 20
                );

                // Light particles suggesting clearing
                player.spawnParticle(Particle.WHITE_ASH, clearLoc, 1,
                        0.2, 0.1, 0.2, 0);
            }
        }
    }

    // Public getters
    public WeatherProgression getWorldProgression(World world) {
        WorldProgressionData data = worldProgressionData.get(world);
        return data != null ? data.getCurrentProgression() : WeatherProgression.CLEAR;
    }
    
    public boolean isInTransition(World world) {
        // Check if we're in a buildup or wind-down phase
        WeatherProgression progression = getWorldProgression(world);
        return progression == WeatherProgression.PRE_STORM || 
               progression == WeatherProgression.WIND_DOWN;
    }

    // Configuration reload
    public void reloadConfig() {
        loadConfiguration();
    }

    // Shutdown
    public void shutdown() {
        if (progressionTask != null) {
            progressionTask.cancel();
        }
        worldProgressionData.clear();
    }
}