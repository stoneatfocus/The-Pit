package MCOasis.thePit.managers;

import MCOasis.thePit.ThePit;
import MCOasis.thePit.models.LootBeacon;
import MCOasis.thePit.models.PitKit;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.*;

public class ConfigManager {

    private final ThePit plugin;

    // Arena bounds
    private Location arenaMin;
    private Location arenaMax;
    private Location respawnPoint;
    private String pitWorldName;

    // Entry trigger blocks (set of locations)
    private final Set<Location> entryBlocks = new LinkedHashSet<>();
    private final Set<Location> noFallBlocks = new LinkedHashSet<>();

    // Kits
    private final Map<String, PitKit> kits = new LinkedHashMap<>();

    // Stand locations
    private final List<Location> standLocations = new ArrayList<>();

    // Loot Beacons
    private final List<LootBeacon> lootBeacons = new ArrayList<>();

    // Surprise egg mobs
    private final List<org.bukkit.entity.EntityType> surpriseEggMobs = new ArrayList<>();

    // WorldGuard lobby region name
    private String lobbyRegion;

    // Edit mode — admins in this set skip kit activation when entering arena
    private final Set<java.util.UUID> editModePlayers = new java.util.HashSet<>();

    public ConfigManager(ThePit plugin) {
        this.plugin = plugin;
    }

    public void load() {
        plugin.saveDefaultConfig();
        plugin.reloadConfig();
        FileConfiguration cfg = plugin.getConfig();

        pitWorldName = cfg.getString("pit-world", "world");
        lobbyRegion = cfg.getString("lobby-region", "lobby");

        // Arena
        ConfigurationSection arena = cfg.getConfigurationSection("arena");
        if (arena != null) {
            arenaMin = loadLocation(arena.getConfigurationSection("min"));
            arenaMax = loadLocation(arena.getConfigurationSection("max"));
        }

        // Respawn
        ConfigurationSection respawn = cfg.getConfigurationSection("respawn");
        if (respawn != null) {
            respawnPoint = loadLocation(respawn);
        }

        // Entry blocks
        entryBlocks.clear();
        loadBlockSet(cfg, "entry-blocks", entryBlocks);

        // No-Fall blocks
        noFallBlocks.clear();
        loadBlockSet(cfg, "no-fall-blocks", noFallBlocks);

        // Stand locations
        standLocations.clear();
        List<Map<?, ?>> stands = cfg.getMapList("stand-locations");
        for (Map<?, ?> map : stands) {
            try {
                String worldName = (String) map.get("world");
                double x = toDouble(map.get("x"));
                double y = toDouble(map.get("y"));
                double z = toDouble(map.get("z"));
                float yaw = map.containsKey("yaw") ? (float) toDouble(map.get("yaw")) : 0f;
                World w = Bukkit.getWorld(worldName);
                if (w != null) standLocations.add(new Location(w, x, y, z, yaw, 0));
            } catch (Exception ignored) {}
        }

        // Loot Beacons
        lootBeacons.clear();
        List<Map<?, ?>> beaconMaps = cfg.getMapList("loot-beacons");
        for (Map<?, ?> map : beaconMaps) {
            LootBeacon beacon = LootBeacon.deserialize(map);
            if (beacon != null) lootBeacons.add(beacon);
        }

        // Kits
        kits.clear();
        ConfigurationSection kitsSection = cfg.getConfigurationSection("kits");
        if (kitsSection != null) {
            for (String kitId : kitsSection.getKeys(false)) {
                ConfigurationSection ks = kitsSection.getConfigurationSection(kitId);
                if (ks != null) kits.put(kitId, PitKit.load(kitId, ks));
            }
        }

        // Surprise egg mobs
        surpriseEggMobs.clear();
        List<String> surpriseEggMobNames = cfg.getStringList("surprise-egg-mobs");
        for (String name : surpriseEggMobNames) {
            try {
                org.bukkit.entity.EntityType type = org.bukkit.entity.EntityType.valueOf(name.toUpperCase());
                surpriseEggMobs.add(type);
            } catch (Exception ignored) {}
        }
    }

    public void save() {
        FileConfiguration cfg = plugin.getConfig();

        cfg.set("pit-world", pitWorldName);
        cfg.set("lobby-region", lobbyRegion);

        // Arena
        if (arenaMin != null) saveLocation(cfg.createSection("arena.min"), arenaMin);
        if (arenaMax != null) saveLocation(cfg.createSection("arena.max"), arenaMax);

        // Respawn
        if (respawnPoint != null) saveLocation(cfg.createSection("respawn"), respawnPoint);

        // Entry blocks
        saveBlockSet(cfg, "entry-blocks", entryBlocks);
        // No-Fall blocks
        saveBlockSet(cfg, "no-fall-blocks", noFallBlocks);

        // Stand locations
        List<Map<String, Object>> standList = new ArrayList<>();
        for (Location loc : standLocations) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("world", loc.getWorld().getName());
            m.put("x", loc.getX());
            m.put("y", loc.getY());
            m.put("z", loc.getZ());
            m.put("yaw", (double) loc.getYaw());
            standList.add(m);
        }
        cfg.set("stand-locations", standList);

        // Loot Beacons
        List<Map<String, Object>> beaconList = new ArrayList<>();
        for (LootBeacon beacon : lootBeacons) {
            beaconList.add(beacon.serialize());
        }
        cfg.set("loot-beacons", beaconList);

        // Kits
        cfg.set("kits", null);
        for (PitKit kit : kits.values()) {
            kit.save(cfg.createSection("kits." + kit.getId()));
        }

        // Surprise egg mobs
        List<String> surpriseEggMobNames = new ArrayList<>();
        for (org.bukkit.entity.EntityType type : surpriseEggMobs) {
            surpriseEggMobNames.add(type.name().toLowerCase());
        }
        cfg.set("surprise-egg-mobs", surpriseEggMobNames);

        plugin.saveConfig();
    }

    // ── Block set helpers ─────────────────────────────────────────────────────

    private void loadBlockSet(FileConfiguration cfg, String key, Set<Location> set) {
        List<Map<?, ?>> blocks = cfg.getMapList(key);
        for (Map<?, ?> map : blocks) {
            try {
                String worldName = (String) map.get("world");
                double x = toDouble(map.get("x"));
                double y = toDouble(map.get("y"));
                double z = toDouble(map.get("z"));
                World w = Bukkit.getWorld(worldName);
                if (w != null) set.add(new Location(w, x, y, z));
            } catch (Exception ignored) {}
        }
    }

    private void saveBlockSet(FileConfiguration cfg, String key, Set<Location> set) {
        List<Map<String, Object>> blockList = new ArrayList<>();
        for (Location loc : set) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("world", loc.getWorld().getName());
            m.put("x", loc.getBlockX());
            m.put("y", loc.getBlockY());
            m.put("z", loc.getBlockZ());
            blockList.add(m);
        }
        cfg.set(key, blockList);
    }

    private Location loadLocation(ConfigurationSection sec) {
        if (sec == null) return null;
        String wName = sec.getString("world", pitWorldName);
        World w = Bukkit.getWorld(wName);
        if (w == null) return null;
        return new Location(w, sec.getDouble("x"), sec.getDouble("y"), sec.getDouble("z"),
                (float) sec.getDouble("yaw", 0), (float) sec.getDouble("pitch", 0));
    }

    private void saveLocation(ConfigurationSection sec, Location loc) {
        sec.set("world", loc.getWorld().getName());
        sec.set("x", loc.getX());
        sec.set("y", loc.getY());
        sec.set("z", loc.getZ());
        sec.set("yaw", (double) loc.getYaw());
        sec.set("pitch", (double) loc.getPitch());
    }

    private double toDouble(Object o) {
        if (o instanceof Number n) return n.doubleValue();
        return Double.parseDouble(o.toString());
    }

    // --- Getters / Setters ---

    public Location getArenaMin() { return arenaMin; }
    public Location getArenaMax() { return arenaMax; }
    public void setArenaMin(Location l) { this.arenaMin = l; }
    public void setArenaMax(Location l) { this.arenaMax = l; }

    public Location getRespawnPoint() { return respawnPoint; }
    public void setRespawnPoint(Location l) { this.respawnPoint = l; }

    public String getPitWorldName() { return pitWorldName; }
    public void setPitWorldName(String name) { this.pitWorldName = name; }
    public String getLobbyRegion() { return lobbyRegion; }

    public Set<Location> getEntryBlocks() { return entryBlocks; }
    public Set<Location> getNoFallBlocks() { return noFallBlocks; }
    public List<Location> getStandLocations() { return standLocations; }
    public List<LootBeacon> getLootBeacons() { return lootBeacons; }
    public List<org.bukkit.entity.EntityType> getSurpriseEggMobs() { return surpriseEggMobs; }

    public Map<String, PitKit> getKits() { return kits; }
    public PitKit getKit(String id) { return kits.get(id.toLowerCase()); }
    public void addKit(PitKit kit) { kits.put(kit.getId().toLowerCase(), kit); }
    public void removeKit(String id) { kits.remove(id.toLowerCase()); }

    public boolean isInsideArena(Location loc) {
        if (arenaMin == null || arenaMax == null) return false;
        if (loc.getWorld() == null || arenaMin.getWorld() == null) return false;
        if (!loc.getWorld().getName().equals(arenaMin.getWorld().getName())) return false;
        double minX = Math.min(arenaMin.getX(), arenaMax.getX());
        double minY = Math.min(arenaMin.getY(), arenaMax.getY());
        double minZ = Math.min(arenaMin.getZ(), arenaMax.getZ());
        double maxX = Math.max(arenaMin.getX(), arenaMax.getX());
        double maxY = Math.max(arenaMin.getY(), arenaMax.getY());
        double maxZ = Math.max(arenaMin.getZ(), arenaMax.getZ());
        double x = loc.getX(), y = loc.getY(), z = loc.getZ();
        return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
    }

    public boolean isEntryBlock(Location loc) {
        return isBlockInSet(loc, entryBlocks);
    }

    public boolean isNoFallBlock(Location loc) {
        return isBlockInSet(loc, noFallBlocks);
    }

    private boolean isBlockInSet(Location loc, Set<Location> set) {
        Location block = loc.toBlockLocation();
        for (Location entry : set) {
            if (entry.toBlockLocation().equals(block)) return true;
        }
        return false;
    }

    public boolean isEditMode(java.util.UUID uuid) { return editModePlayers.contains(uuid); }
    public void setEditMode(java.util.UUID uuid, boolean on) {
        if (on) editModePlayers.add(uuid); else editModePlayers.remove(uuid);
    }
    public Set<java.util.UUID> getEditModePlayers() { return editModePlayers; }
}
