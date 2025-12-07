package com.orbismc.orbisClimate;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Updated WindManager that integrates seamlessly with WeatherSequence system
 * Wind is now driven by weather types instead of being a separate random system
 */
public class WindManager {

    private final OrbisClimate plugin;
    private final Random random;
    private final WeatherForecast weatherForecast;
    private BukkitTask windTask;

    // Wind configuration
    private int interiorHeightDistance;
    private int maxParticles;
    private double particleRange;
    private boolean windEnabled;
    private int minWindHeight;

    // Wind state per world
    private final Map<World, WindData> worldWindData = new HashMap<>();

    // Blocks that don't count as "solid ceiling"
    private final Set<Material> bannedBlocks = new HashSet<>();

    // Cache for exposure calculations
    private final Map<String, Boolean> locationExposureCache = new ConcurrentHashMap<>();
    private final Map<String, Long> exposureCacheTimestamps = new ConcurrentHashMap<>();
    private static final long EXPOSURE_CACHE_DURATION = 15000; // 15 seconds

    public WindManager(OrbisClimate plugin, Random random, WeatherForecast weatherForecast) {
        this.plugin = plugin;
        this.random = random;
        this.weatherForecast = weatherForecast;

        loadConfig();
        initializeBannedBlocks();
        startWindSystem();
    }

    private void loadConfig() {
        interiorHeightDistance = plugin.getConfig().getInt("wind.interior_height_distance", 50);
        maxParticles = plugin.getConfig().getInt("wind.max_particles", 50);
        particleRange = plugin.getConfig().getDouble("wind.particle_range", 8.0);
        windEnabled = plugin.getConfig().getBoolean("wind.enabled", true);
        minWindHeight = plugin.getConfig().getInt("wind.min_height", 50);
    }

    private void initializeBannedBlocks() {
        // Add blocks that shouldn't count as solid ceiling
        bannedBlocks.addAll(Arrays.asList(
                Material.SNOW, Material.LADDER, Material.VINE,
                Material.TORCH, Material.WALL_TORCH,
                Material.REDSTONE_TORCH, Material.REDSTONE_WALL_TORCH,
                Material.SOUL_TORCH, Material.SOUL_WALL_TORCH
        ));

        // Add all carpet types
        for (Material mat : Material.values()) {
            if (mat.name().contains("_CARPET")) {
                bannedBlocks.add(mat);
            }
        }

        // Add all leaf types - leaves shouldn't count as solid ceiling
        for (Material mat : Material.values()) {
            if (mat.name().contains("_LEAVES")) {
                bannedBlocks.add(mat);
            }
        }
    }

    private void startWindSystem() {
        if (!windEnabled) return;

        windTask = Bukkit.getScheduler().runTaskTimer(plugin, this::updateWind, 0L, 20L);
    }

    private void updateWind() {
        for (World world : Bukkit.getWorlds()) {
            updateWorldWind(world);
        }
    }

    private void updateWorldWind(World world) {
        WindData windData = worldWindData.get(world);
        if (windData == null) {
            windData = new WindData();
            worldWindData.put(world, windData);
        }

        // Get current weather from sequence system
        WeatherSequence.WeatherType currentWeather = weatherForecast.getCurrentSequenceWeather(world);
        
        // Update wind based on weather type
        updateWindFromWeather(windData, currentWeather);

        // Update wind direction occasionally
        if (random.nextInt(200) == 0) {
            windData.updateDirection(random);
        }

        // Process players
        for (Player player : world.getPlayers()) {
            // Skip if player has particles disabled
            if (!plugin.isPlayerParticlesEnabled(player)) {
                continue;
            }
            
            // Check minimum height requirement for wind effects
            if (player.getLocation().getBlockY() < minWindHeight) {
                continue;
            }

            if (player.isDead() || isPlayerIndoors(player)) {
                continue;
            }

            // Only create wind effects if weather has wind
            if (currentWeather.hasWind() && windData.isWindActive()) {
                createWindEffects(player, windData, currentWeather);
            }
        }
    }

    /**
     * Update wind data based on current weather type
     */
    private void updateWindFromWeather(WindData windData, WeatherSequence.WeatherType weatherType) {
        if (weatherType.hasWind()) {
            // Weather type includes wind - activate it
            double targetIntensity = weatherType.getWindIntensity();
            
            if (!windData.isWindActive()) {
                // Start wind event
                windData.startWeatherDrivenWind(targetIntensity);
                
                if (plugin.getConfig().getBoolean("debug.log_wind_events", false)) {
                    plugin.getLogger().info("Wind activated by weather: " + weatherType.getDisplayName() + 
                        " (intensity: " + targetIntensity + ")");
                }
            } else {
                // Update wind intensity to match weather
                windData.updateWindIntensity(targetIntensity);
            }
        } else {
            // Weather type has no wind - deactivate if currently active
            if (windData.isWindActive() && windData.isWeatherDriven()) {
                windData.stopWeatherDrivenWind();
                
                if (plugin.getConfig().getBoolean("debug.log_wind_events", false)) {
                    plugin.getLogger().info("Wind deactivated by weather: " + weatherType.getDisplayName());
                }
            }
        }
    }

    public boolean hasActiveWind(World world) {
        WindData windData = worldWindData.get(world);
        return windData != null && windData.isWindActive();
    }

    private void createWindEffects(Player player, WindData windData, WeatherSequence.WeatherType weatherType) {
        Location loc = player.getLocation();
        Vector windDirection = windData.getWindDirection();
        double force = windData.getCurrentForce();

        // Add delay between wind gusts
        if (windData.getLastGustTime() + 40 > System.currentTimeMillis() / 50) {
            return;
        }
        windData.setLastGustTime(System.currentTimeMillis() / 50);

        // Create particle effects based on weather type
        createWeatherWindParticles(player, windDirection, force, weatherType);
    }

    private void createWeatherWindParticles(Player player, Vector windDirection, double force, WeatherSequence.WeatherType weatherType) {
        Location loc = player.getLocation();

        int particleCount = (int) (maxParticles * 0.4 * force);
        particleCount = Math.max(2, Math.min(particleCount, maxParticles / 2));

        for (int i = 0; i < particleCount; i++) {
            double offsetX = (random.nextDouble() - 0.5) * particleRange;
            double offsetY = random.nextDouble() * 4 - 0.5;
            double offsetZ = (random.nextDouble() - 0.5) * particleRange;

            Location particleLoc = loc.clone().add(offsetX, offsetY, offsetZ);
            Vector velocity = windDirection.clone().multiply(force * 0.8);

            // Choose particle type based on weather
            Particle particleType = getWindParticleForWeather(weatherType);
            player.spawnParticle(particleType, particleLoc, 1,
                    velocity.getX(), velocity.getY(), velocity.getZ(), 0);
        }
    }

    /**
     * Get appropriate wind particle for weather type
     */
    private Particle getWindParticleForWeather(WeatherSequence.WeatherType weatherType) {
        switch (weatherType) {
            case SUNNY_BREEZY:
            case SUNNY_WINDY:
                return Particle.WHITE_ASH; // Light, airy particles for clear weather
                
            case RAINY_WINDY:
            case HEAVY_RAIN_WINDY:
                return Particle.DRIPPING_WATER; // Water droplets for rainy wind
                
            case THUNDERSTORM_WINDY:
                return Particle.LARGE_SMOKE; // Dramatic particles for storms
                
            default:
                return Particle.WHITE_ASH; // Default wind particles
        }
    }

    // Indoor detection with caching (unchanged)
    public boolean isPlayerIndoors(Player player) {
        Location loc = player.getLocation();
        String locationKey = getLocationKey(loc);
        long currentTime = System.currentTimeMillis();
        
        // Check cache first
        Long cacheTime = exposureCacheTimestamps.get(locationKey);
        if (cacheTime != null && (currentTime - cacheTime) < EXPOSURE_CACHE_DURATION) {
            Boolean cached = locationExposureCache.get(locationKey);
            if (cached != null) {
                return !cached; // Cache stores exposure, we want indoor status
            }
        }

        // Calculate exposure
        boolean isExposed = hasOverheadShelter(loc) ? false : isLocationExposed(loc);
        
        // Cache result
        locationExposureCache.put(locationKey, isExposed);
        exposureCacheTimestamps.put(locationKey, currentTime);
        
        // Clean cache periodically
        if (random.nextInt(200) == 0) {
            cleanExposureCache(currentTime);
        }
        
        return !isExposed;
    }

    private String getLocationKey(Location loc) {
        // Round to 5-block chunks for caching
        int chunkX = loc.getBlockX() / 5;
        int chunkZ = loc.getBlockZ() / 5;
        int chunkY = loc.getBlockY() / 5;
        return loc.getWorld().getName() + ":" + chunkX + ":" + chunkY + ":" + chunkZ;
    }

    private void cleanExposureCache(long currentTime) {
        exposureCacheTimestamps.entrySet().removeIf(entry -> {
            if (currentTime - entry.getValue() > EXPOSURE_CACHE_DURATION) {
                locationExposureCache.remove(entry.getKey());
                return true;
            }
            return false;
        });
    }

    private boolean hasOverheadShelter(Location loc) {
        Block block = loc.clone().add(0, 2, 0).getBlock();
        for (int i = 0; i < interiorHeightDistance; i++) {
            if (block.getType().isSolid() && !bannedBlocks.contains(block.getType())) {
                return true;
            }
            block = block.getRelative(BlockFace.UP);
        }
        return false;
    }

    private boolean isLocationExposed(Location loc) {
        // Simplified raycast detection
        Vector[] rayDirections = {
            new Vector(0, 1, 0),     // Up
            new Vector(1, 0.5, 0),   // Northeast up
            new Vector(-1, 0.5, 0),  // Northwest up
            new Vector(0, 0.5, 1),   // Southeast up
            new Vector(0, 0.5, -1)   // Southwest up
        };
        
        int exposedRays = 0;
        int totalRays = rayDirections.length;
        
        for (Vector direction : rayDirections) {
            if (!isRayBlocked(loc, direction, 8)) {
                exposedRays++;
            }
        }
        
        // If more than 40% of rays are exposed, consider location exposed
        return (double) exposedRays / totalRays > 0.4;
    }

    private boolean isRayBlocked(Location start, Vector direction, int maxDistance) {
        Location current = start.clone();
        
        for (int i = 0; i < maxDistance; i++) {
            current.add(direction);
            Block block = current.getBlock();
            
            if (block.getType().isSolid() && !bannedBlocks.contains(block.getType())) {
                return true;
            }
        }
        
        return false;
    }

    public void clearPlayerCache(Player player) {
        // Clear player-specific cached data
        String playerWorld = player.getWorld().getName();
        locationExposureCache.entrySet().removeIf(entry -> 
            entry.getKey().startsWith(playerWorld + ":"));
        exposureCacheTimestamps.entrySet().removeIf(entry -> 
            entry.getKey().startsWith(playerWorld + ":"));
    }

    public void clearAllCaches() {
        locationExposureCache.clear();
        exposureCacheTimestamps.clear();
    }

    public void shutdown() {
        if (windTask != null) {
            windTask.cancel();
        }
        worldWindData.clear();
        clearAllCaches();
    }

    public void reloadConfig() {
        loadConfig();
        plugin.getLogger().info("Wind configuration reloaded!");
    }

    // Inner class to track wind data per world - updated for weather integration
    private static class WindData {
        private Vector windDirection;
        private double windIntensity;
        private double currentForce;
        private int gustPhase = 0;
        private boolean windActive;
        private boolean weatherDriven; // New: track if wind is driven by weather
        private long lastGustTime;

        public WindData() {
            Random rand = new Random();
            int direction = rand.nextInt(4);
            switch (direction) {
                case 0: windDirection = new Vector(0, 0, -1); break;
                case 1: windDirection = new Vector(1, 0, 0); break;
                case 2: windDirection = new Vector(0, 0, 1); break;
                case 3: windDirection = new Vector(-1, 0, 0); break;
            }
            windIntensity = 0;
            currentForce = 0;
            windActive = false;
            weatherDriven = false;
            lastGustTime = 0;
        }

        public void startWeatherDrivenWind(double intensity) {
            windIntensity = intensity;
            windActive = true;
            weatherDriven = true;
            gustPhase = 0;
            updateWindGusts();
        }

        public void stopWeatherDrivenWind() {
            windActive = false;
            weatherDriven = false;
            windIntensity = 0;
            currentForce = 0;
        }

        public void updateWindIntensity(double newIntensity) {
            if (weatherDriven) {
                windIntensity = newIntensity;
                updateWindGusts();
            }
        }

        private void updateWindGusts() {
            if (!windActive) return;
            
            gustPhase++;
            double gustCycle = gustPhase / 60.0;
            double gustStrength = Math.sin(gustCycle) * 0.3;

            if (gustPhase % 20 == 0) {
                gustStrength += (Math.random() - 0.5) * 0.1;
            }

            if (gustPhase % (100 + (int)(Math.random() * 60)) == 0) {
                gustStrength += 0.4 + (Math.random() * 0.3);
            }

            currentForce = windIntensity * (0.7 + gustStrength);
            currentForce = Math.max(0, Math.min(currentForce, windIntensity * 1.5));
        }

        public void updateDirection(Random random) {
            if (random.nextInt(1200) == 0) {
                int direction = random.nextInt(4);
                switch (direction) {
                    case 0: windDirection = new Vector(0, 0, -1); break;
                    case 1: windDirection = new Vector(1, 0, 0); break;
                    case 2: windDirection = new Vector(0, 0, 1); break;
                    case 3: windDirection = new Vector(-1, 0, 0); break;
                }
            }
        }

        // Getters
        public Vector getWindDirection() { return windDirection.clone(); }
        public double getCurrentForce() { return windActive ? currentForce : 0; }
        public boolean isWindActive() { return windActive; }
        public boolean isWeatherDriven() { return weatherDriven; }
        public long getLastGustTime() { return lastGustTime; }
        public void setLastGustTime(long time) { lastGustTime = time; }
    }
}