package MCOasis.thePit.managers;

import MCOasis.thePit.ThePit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class StatsManager {

    private final ThePit plugin;
    private final File dataFile;
    private FileConfiguration data;

    // in-memory caches
    private final Map<UUID, Integer> kills   = new HashMap<>();
    private final Map<UUID, Integer> deaths  = new HashMap<>();
    private final Map<UUID, Integer> streak  = new HashMap<>();
    private final Map<UUID, Integer> bestStreak = new HashMap<>();

    public StatsManager(ThePit plugin) {
        this.plugin = plugin;
        this.dataFile = new File(plugin.getDataFolder(), "stats.yml");
    }

    public void load() {
        if (!dataFile.exists()) {
            try { dataFile.createNewFile(); } catch (IOException e) { e.printStackTrace(); }
        }
        data = YamlConfiguration.loadConfiguration(dataFile);

        if (data.isConfigurationSection("players")) {
            for (String uuidStr : data.getConfigurationSection("players").getKeys(false)) {
                try {
                    UUID uuid = UUID.fromString(uuidStr);
                    String path = "players." + uuidStr + ".";
                    kills.put(uuid,  data.getInt(path + "kills", 0));
                    deaths.put(uuid, data.getInt(path + "deaths", 0));
                    streak.put(uuid, data.getInt(path + "streak", 0));
                    bestStreak.put(uuid, data.getInt(path + "best-streak", 0));
                } catch (Exception ignored) {}
            }
        }
    }

    public void save() {
        for (UUID uuid : kills.keySet()) {
            String path = "players." + uuid + ".";
            data.set(path + "kills",  kills.getOrDefault(uuid, 0));
            data.set(path + "deaths", deaths.getOrDefault(uuid, 0));
            data.set(path + "streak", streak.getOrDefault(uuid, 0));
            data.set(path + "best-streak", bestStreak.getOrDefault(uuid, 0));
        }
        try { data.save(dataFile); } catch (IOException e) { e.printStackTrace(); }
    }

    public void addKill(UUID uuid) {
        int k = kills.getOrDefault(uuid, 0) + 1;
        kills.put(uuid, k);
        int s = streak.getOrDefault(uuid, 0) + 1;
        streak.put(uuid, s);
        if (s > bestStreak.getOrDefault(uuid, 0)) bestStreak.put(uuid, s);
        save();
    }

    public void addDeath(UUID uuid) {
        deaths.put(uuid, deaths.getOrDefault(uuid, 0) + 1);
        streak.put(uuid, 0);
        save();
    }

    public int getKills(UUID uuid)      { return kills.getOrDefault(uuid, 0); }
    public int getDeaths(UUID uuid)     { return deaths.getOrDefault(uuid, 0); }
    public int getStreak(UUID uuid)     { return streak.getOrDefault(uuid, 0); }
    public int getBestStreak(UUID uuid) { return bestStreak.getOrDefault(uuid, 0); }

    public double getKD(UUID uuid) {
        int d = deaths.getOrDefault(uuid, 0);
        int k = kills.getOrDefault(uuid, 0);
        return d == 0 ? k : Math.round((double) k / d * 100.0) / 100.0;
    }

    public void resetPlayer(UUID uuid) {
        kills.put(uuid, 0);
        deaths.put(uuid, 0);
        streak.put(uuid, 0);
        bestStreak.put(uuid, 0);
        save();
    }

    /** Top kills leaderboard, sorted descending */
    public Map<UUID, Integer> getAllKills() { return kills; }

    /** Returns UUIDs sorted by kills descending, limited to top N */
    public java.util.List<UUID> getTopKills(int limit) {
        return kills.entrySet().stream()
                .sorted(Map.Entry.<UUID, Integer>comparingByValue().reversed())
                .limit(limit).map(Map.Entry::getKey)
                .collect(java.util.stream.Collectors.toList());
    }

    /** Returns UUIDs sorted by deaths descending, limited to top N */
    public java.util.List<UUID> getTopDeaths(int limit) {
        return deaths.entrySet().stream()
                .sorted(Map.Entry.<UUID, Integer>comparingByValue().reversed())
                .limit(limit).map(Map.Entry::getKey)
                .collect(java.util.stream.Collectors.toList());
    }

    /** Returns UUIDs sorted by best streak descending, limited to top N */
    public java.util.List<UUID> getTopBestStreak(int limit) {
        return bestStreak.entrySet().stream()
                .sorted(Map.Entry.<UUID, Integer>comparingByValue().reversed())
                .limit(limit).map(Map.Entry::getKey)
                .collect(java.util.stream.Collectors.toList());
    }

    /** Returns UUIDs sorted by K/D descending, limited to top N */
    public java.util.List<UUID> getTopKD(int limit) {
        return kills.keySet().stream()
                .sorted((a, b) -> Double.compare(getKD(b), getKD(a)))
                .limit(limit)
                .collect(java.util.stream.Collectors.toList());
    }
}
