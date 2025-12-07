package com.orbismc.orbisClimate;

import java.util.ArrayList;
import java.util.List;

/**
 * Core weather sequence system - replaces rigid hourly forecasts
 * with flexible build-up → main event → wind-down periods
 */
public class WeatherSequence {
    
    public enum WeatherType {
        // Base weather types (no wind)
        CLEAR("Clear", false, 0.0, 0, 0),
        LIGHT_RAIN("Light Rain", false, 0.0, 1, 0),
        HEAVY_RAIN("Heavy Rain", false, 0.0, 2, 0),
        THUNDERSTORM("Thunderstorm", false, 0.0, 2, 1),
        SNOW("Snow", false, 0.0, 1, 0),
        
        // Wind variations
        SUNNY_BREEZY("Sunny & Breezy", true, 0.3, 0, 0),
        SUNNY_WINDY("Sunny & Windy", true, 0.6, 0, 0),
        RAINY_WINDY("Rainy & Windy", true, 0.4, 1, 0),
        HEAVY_RAIN_WINDY("Heavy Rain & Windy", true, 0.7, 2, 0),
        THUNDERSTORM_WINDY("Thunderstorm & Windy", true, 0.9, 2, 1),
        
        // Transition phases (for build-up/wind-down)
        SKY_DARKENING("Sky Darkening", false, 0.0, 0, 0),
        CLOUD_BUILDUP("Cloud Buildup", false, 0.0, 0, 0),
        DRIZZLE("Drizzle", false, 0.0, 1, 0),
        LIGHT_FLURRIES("Light Flurries", false, 0.0, 1, 0);

        private final String displayName;
        private final boolean hasWind;
        private final double windIntensity;
        private final int rainIntensity;
        private final int thunderIntensity;

        WeatherType(String displayName, boolean hasWind, double windIntensity, int rainIntensity, int thunderIntensity) {
            this.displayName = displayName;
            this.hasWind = hasWind;
            this.windIntensity = windIntensity;
            this.rainIntensity = rainIntensity;
            this.thunderIntensity = thunderIntensity;
        }

        public String getDisplayName() { return displayName; }
        public boolean hasWind() { return hasWind; }
        public double getWindIntensity() { return windIntensity; }
        public int getRainIntensity() { return rainIntensity; }
        public int getThunderIntensity() { return thunderIntensity; }
    }
    
    public static class WeatherPhase {
        private final int durationMinutes;
        private final WeatherType weatherType;
        private final double intensity;
        private final long startTime;
        private final long endTime;
        
        public WeatherPhase(int durationMinutes, WeatherType weatherType, double intensity, long startTime) {
            this.durationMinutes = durationMinutes;
            this.weatherType = weatherType;
            this.intensity = intensity;
            this.startTime = startTime;
            this.endTime = startTime + (durationMinutes * 60L * 1000L); // Convert to milliseconds
        }
        
        public int getDurationMinutes() { return durationMinutes; }
        public WeatherType getWeatherType() { return weatherType; }
        public double getIntensity() { return intensity; }
        public long getStartTime() { return startTime; }
        public long getEndTime() { return endTime; }
        
        public boolean isActive(long currentTime) {
            return currentTime >= startTime && currentTime < endTime;
        }
        
        public double getProgressPercent(long currentTime) {
            if (currentTime < startTime) return 0.0;
            if (currentTime >= endTime) return 1.0;
            
            long elapsed = currentTime - startTime;
            long duration = endTime - startTime;
            return (double) elapsed / duration;
        }
    }
    
    private final WeatherPhase buildup;
    private final WeatherPhase mainEvent;
    private final WeatherPhase windDown;
    private final long sequenceStartTime;
    private final long sequenceEndTime;
    
    public WeatherSequence(WeatherPhase buildup, WeatherPhase mainEvent, WeatherPhase windDown) {
        this.buildup = buildup;
        this.mainEvent = mainEvent;
        this.windDown = windDown;
        this.sequenceStartTime = (buildup != null) ? buildup.getStartTime() : mainEvent.getStartTime();
        this.sequenceEndTime = (windDown != null) ? windDown.getEndTime() : mainEvent.getEndTime();
    }
    
    // Builder pattern for easy creation
    public static class Builder {
        private WeatherPhase buildup;
        private WeatherPhase mainEvent;
        private WeatherPhase windDown;
        private long currentTime;
        
        public Builder(long startTime) {
            this.currentTime = startTime;
        }
        
        public Builder buildup(int durationMinutes, WeatherType weatherType) {
            this.buildup = new WeatherPhase(durationMinutes, weatherType, 1.0, currentTime);
            this.currentTime += durationMinutes * 60L * 1000L;
            return this;
        }
        
        public Builder mainEvent(int durationMinutes, WeatherType weatherType) {
            this.mainEvent = new WeatherPhase(durationMinutes, weatherType, 1.0, currentTime);
            this.currentTime += durationMinutes * 60L * 1000L;
            return this;
        }
        
        public Builder windDown(int durationMinutes, WeatherType weatherType) {
            this.windDown = new WeatherPhase(durationMinutes, weatherType, 0.5, currentTime);
            this.currentTime += durationMinutes * 60L * 1000L;
            return this;
        }
        
        public WeatherSequence build() {
            if (mainEvent == null) {
                throw new IllegalStateException("Weather sequence must have a main event");
            }
            return new WeatherSequence(buildup, mainEvent, windDown);
        }
    }
    
    // Get current active phase
    public WeatherPhase getCurrentPhase(long currentTime) {
        if (buildup != null && buildup.isActive(currentTime)) {
            return buildup;
        }
        if (mainEvent.isActive(currentTime)) {
            return mainEvent;
        }
        if (windDown != null && windDown.isActive(currentTime)) {
            return windDown;
        }
        return null; // Sequence is not active
    }
    
    // Get current weather type
    public WeatherType getCurrentWeather(long currentTime) {
        WeatherPhase currentPhase = getCurrentPhase(currentTime);
        return currentPhase != null ? currentPhase.getWeatherType() : WeatherType.CLEAR;
    }
    
    // Check if sequence is currently active
    public boolean isActive(long currentTime) {
        return currentTime >= sequenceStartTime && currentTime < sequenceEndTime;
    }
    
    // Get total duration in minutes
    public int getTotalDurationMinutes() {
        int total = mainEvent.getDurationMinutes();
        if (buildup != null) total += buildup.getDurationMinutes();
        if (windDown != null) total += windDown.getDurationMinutes();
        return total;
    }
    
    // Get sequence progress (0.0 to 1.0)
    public double getSequenceProgress(long currentTime) {
        if (currentTime < sequenceStartTime) return 0.0;
        if (currentTime >= sequenceEndTime) return 1.0;
        
        long elapsed = currentTime - sequenceStartTime;
        long duration = sequenceEndTime - sequenceStartTime;
        return (double) elapsed / duration;
    }
    
    // Get all phases as list
    public List<WeatherPhase> getAllPhases() {
        List<WeatherPhase> phases = new ArrayList<>();
        if (buildup != null) phases.add(buildup);
        phases.add(mainEvent);
        if (windDown != null) phases.add(windDown);
        return phases;
    }
    
    // Get readable description
    public String getDescription() {
        StringBuilder desc = new StringBuilder();
        
        if (buildup != null) {
            desc.append(buildup.getDurationMinutes()).append("min ").append(buildup.getWeatherType().getDisplayName());
            desc.append(" → ");
        }
        
        desc.append(mainEvent.getDurationMinutes()).append("min ").append(mainEvent.getWeatherType().getDisplayName());
        
        if (windDown != null) {
            desc.append(" → ");
            desc.append(windDown.getDurationMinutes()).append("min ").append(windDown.getWeatherType().getDisplayName());
        }
        
        return desc.toString();
    }
    
    // Getters
    public WeatherPhase getBuildup() { return buildup; }
    public WeatherPhase getMainEvent() { return mainEvent; }
    public WeatherPhase getWindDown() { return windDown; }
    public long getSequenceStartTime() { return sequenceStartTime; }
    public long getSequenceEndTime() { return sequenceEndTime; }
}