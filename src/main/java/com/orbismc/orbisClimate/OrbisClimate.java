package com.orbismc.orbisClimate;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

public class OrbisClimate extends JavaPlugin implements Listener {

    private WindManager windManager;
    private WeatherForecast weatherForecast;
    private WeatherProgressionManager weatherProgressionManager;
    private SnowPlacementListener snowPlacementListener;
    private Random random;

    // Player particle preferences
    private final Map<Player, Boolean> playerParticleSettings = new HashMap<>();

    @Override
    public void onEnable() {
        getLogger().info("Starting OrbisClimate plugin initialization...");

        try {
            // Save default config
            saveDefaultConfig();
            getLogger().info("✓ Config saved successfully");

            // Initialize random
            random = new Random();
            getLogger().info("✓ Random initialized");

            // DISABLE VANILLA WEATHER SYSTEM FIRST
            disableVanillaWeather();

            // Initialize weather forecast system
            getLogger().info("Initializing weather forecast system...");
            weatherForecast = new WeatherForecast(this);
            getLogger().info("✓ Weather forecast system initialized");

            // Initialize wind manager
            getLogger().info("Initializing wind manager...");
            windManager = new WindManager(this, random, weatherForecast);
            getLogger().info("✓ Wind manager initialized");

            // Initialize weather progression manager
            getLogger().info("Initializing weather progression manager...");
            weatherProgressionManager = new WeatherProgressionManager(this, weatherForecast);
            getLogger().info("✓ Weather progression manager initialized");

            // Initialize snow placement prevention listener
            getLogger().info("Initializing snow placement prevention...");
            snowPlacementListener = new SnowPlacementListener(this);
            getLogger().info("✓ Snow placement prevention initialized");

            // Register event listeners
            getServer().getPluginManager().registerEvents(this, this);
            getServer().getPluginManager().registerEvents(snowPlacementListener, this);
            getLogger().info("✓ Event listeners registered");

            // Register commands
            getLogger().info("Registering commands...");
            ClimateCommand climateCommand = new ClimateCommand(this);

            // Register main command
            if (getCommand("climate") != null) {
                getCommand("climate").setExecutor(climateCommand);
                getCommand("climate").setTabCompleter(climateCommand);
                getLogger().info("✓ Climate command registered successfully");
            } else {
                getLogger().severe("✗ Failed to register climate command - command not found in plugin.yml!");
            }

            // Start main weather system task
            getLogger().info("Starting weather system tasks...");
            startWeatherSystemTasks();
            getLogger().info("✓ Weather system tasks started");

            getLogger().info("OrbisClimate has been enabled successfully!");

            // Print integration status
            if (weatherForecast.isRealisticSeasonsEnabled()) {
                getLogger().info("✓ RealisticSeasons integration: ENABLED");
            } else {
                getLogger().warning("⚠ RealisticSeasons integration: DISABLED (using vanilla time)");
            }

            // Print feature status
            printFeatureStatus();

        } catch (Exception e) {
            getLogger().severe("✗ Failed to enable OrbisClimate: " + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * Start weather system tasks
     */
    private void startWeatherSystemTasks() {
        // Main weather task - Use configurable interval with default of 2 minutes
        int weatherUpdateInterval = getConfig().getInt("weather.update_interval_ticks", 2400);
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            try {
                // Update weather forecast for all worlds FIRST
                Bukkit.getWorlds().forEach(world -> {
                    try {
                        // The forecast system is the single source of truth
                        weatherForecast.checkAndUpdateForecast(world);
                        
                    } catch (Exception e) {
                        getLogger().warning("Error updating forecast for world " + world.getName() + ": " + e.getMessage());
                    }
                });

            } catch (Exception e) {
                getLogger().severe("Error in weather system task: " + e.getMessage());
                e.printStackTrace();
            }
        }, 0L, weatherUpdateInterval);

        // Player cache cleanup task - less frequent for better performance
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            try {
                // Clean up wind manager data for offline players
                for (Player player : getServer().getOnlinePlayers()) {
                    if (!player.isOnline()) {
                        windManager.clearPlayerCache(player);
                    }
                }
            } catch (Exception e) {
                getLogger().severe("Error in cache cleanup task: " + e.getMessage());
                e.printStackTrace();
            }
        }, 12000L, 12000L); // Every 10 minutes
    }

    /**
     * Completely disable vanilla Minecraft weather system
     */
    private void disableVanillaWeather() {
        if (!getConfig().getBoolean("weather_control.disable_vanilla_weather", true)) {
            getLogger().info("Vanilla weather disabling is disabled in config");
            return;
        }

        getLogger().info("Disabling vanilla weather system...");

        // Disable weather for all worlds immediately
        for (World world : Bukkit.getWorlds()) {
            disableWeatherForWorld(world);
        }

        // Create a task to prevent vanilla weather from ever starting
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (World world : Bukkit.getWorlds()) {
                // Prevent vanilla weather from starting
                if (world.hasStorm() && !isOurWeatherActive(world)) {
                    world.setStorm(false);
                    world.setWeatherDuration(Integer.MAX_VALUE);
                }
                if (world.isThundering() && !isOurWeatherActive(world)) {
                    world.setThundering(false);
                    world.setThunderDuration(Integer.MAX_VALUE);
                }
            }
        }, 0L, 400L); // Check every 20 seconds

        getLogger().info("✓ Vanilla weather system disabled");
    }

    /**
     * Disable weather for a specific world
     */
    private void disableWeatherForWorld(World world) {
        world.setStorm(false);
        world.setThundering(false);
        world.setWeatherDuration(Integer.MAX_VALUE);
        world.setThunderDuration(Integer.MAX_VALUE);
    }

    /**
     * Check if our weather system is controlling this world's weather
     */
    private boolean isOurWeatherActive(World world) {
        if (weatherForecast == null) return false;

        WeatherForecast.WeatherType currentWeather = weatherForecast.getCurrentWeather(world);
        return currentWeather != null &&
               (currentWeather.getRainIntensity() > 0 || currentWeather.getThunderIntensity() > 0);
    }

    /**
     * Print feature status
     */
    private void printFeatureStatus() {
        getLogger().info("=== Feature Status ===");
        getLogger().info("Wind System: " + (getConfig().getBoolean("wind.enabled", true) ? "ENABLED" : "DISABLED"));
        
        // Weather progression status
        boolean progressionEnabled = getConfig().getBoolean("weather_progression.enabled", true);
        
        getLogger().info("Weather Progression: " + (progressionEnabled ? "ENABLED" : "DISABLED"));
        
        getLogger().info("Vanilla Weather: " + (getConfig().getBoolean("weather_control.disable_vanilla_weather", true) ? "DISABLED" : "ENABLED"));
        getLogger().info("Snow Placement Prevention: " + (getConfig().getBoolean("weather_control.prevent_snow_placement", true) ? "ENABLED" : "DISABLED"));
    }

    @Override
    public void onDisable() {
        getLogger().info("Disabling OrbisClimate...");

        try {
            // Re-enable vanilla weather if configured to do so
            if (getConfig().getBoolean("weather_control.restore_vanilla_on_shutdown", true)) {
                getLogger().info("Restoring vanilla weather system...");
                for (World world : Bukkit.getWorlds()) {
                    world.setWeatherDuration(0);
                    world.setThunderDuration(0);
                }
                getLogger().info("✓ Vanilla weather system restored");
            }

            // Cancel all tasks first to prevent new operations
            Bukkit.getScheduler().cancelTasks(this);
            getLogger().info("✓ All scheduled tasks cancelled");

            // Then shutdown managers in reverse dependency order
            if (weatherProgressionManager != null) {
                weatherProgressionManager.shutdown();
                getLogger().info("✓ Weather progression manager shut down");
            }
            if (windManager != null) {
                windManager.shutdown();
                getLogger().info("✓ Wind manager shut down");
            }
            if (weatherForecast != null) {
                weatherForecast.shutdown();
                getLogger().info("✓ Weather forecast shut down");
            }

            // Clear all data structures
            playerParticleSettings.clear();

        } catch (Exception e) {
            getLogger().severe("Error shutting down managers: " + e.getMessage());
            e.printStackTrace();
        }

        getLogger().info("OrbisClimate has been disabled!");
    }

    // Event handlers for player management
    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        // Initialize default particle settings
        playerParticleSettings.put(player, true);
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();

        // Clean up particle settings
        playerParticleSettings.remove(player);

        // Clean up wind manager cache
        if (windManager != null) {
            windManager.clearPlayerCache(player);
        }
    }

    // Configuration reload method
    public void reloadConfiguration() {
        reloadConfig();

        if (windManager != null) {
            windManager.reloadConfig();
        }
        if (weatherProgressionManager != null) {
            weatherProgressionManager.reloadConfig();
        }
        if (snowPlacementListener != null) {
            snowPlacementListener.reloadConfig();
        }

        getLogger().info("Configuration reloaded for all managers!");
    }

    // Particle setting methods
    public boolean isPlayerParticlesEnabled(Player player) {
        return playerParticleSettings.getOrDefault(player, true);
    }

    public void setPlayerParticlesEnabled(Player player, boolean enabled) {
        playerParticleSettings.put(player, enabled);
    }

    // Getters for managers
    public Random getRandom() {
        return random;
    }

    public WeatherForecast getWeatherForecast() {
        return weatherForecast;
    }

    public WindManager getWindManager() {
        return windManager;
    }

    public WeatherProgressionManager getWeatherProgressionManager() {
        return weatherProgressionManager;
    }
}