package MCOasis.thePit.models;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Represents one Loot Beacon location with its loot table and cooldown.
 * Each beacon has a list of possible drops (material + chance%) and a cooldown in seconds.
 */
public class LootBeacon {

    private Location location;
    private int cooldownSeconds;
    private final List<LootEntry> lootTable;

    public LootBeacon(Location location, int cooldownSeconds) {
        this.location = location;
        this.cooldownSeconds = cooldownSeconds;
        this.lootTable = new ArrayList<>();
    }

    // ── Loot Entry ────────────────────────────────────────────────────────────

    public static class LootEntry {
        private String id;
        private String displayName;
        private Material material;
        private double chance;
        private int quantity; // how many to give when collected

        public LootEntry(String id, String displayName, Material material, double chance) {
            this.id = id;
            this.displayName = displayName;
            this.material = material;
            this.chance = chance;
            this.quantity = 1;
        }

        public LootEntry(String id, String displayName, Material material, double chance, int quantity) {
            this.id = id;
            this.displayName = displayName;
            this.material = material;
            this.chance = chance;
            this.quantity = Math.max(1, quantity);
        }

        public String getId() { return id; }
        public void setId(String id) { this.id = id; }
        public String getDisplayName() { return displayName; }
        public void setDisplayName(String displayName) { this.displayName = displayName; }
        public Material getMaterial() { return material; }
        public void setMaterial(Material material) { this.material = material; }
        public double getChance() { return chance; }
        public void setChance(double chance) { this.chance = chance; }
        public int getQuantity() { return quantity; }
        public void setQuantity(int quantity) { this.quantity = Math.max(1, quantity); }
    }

    // ── Getters / Setters ─────────────────────────────────────────────────────

    public Location getLocation() { return location; }
    public void setLocation(Location location) { this.location = location; }
    public int getCooldownSeconds() { return cooldownSeconds; }
    public void setCooldownSeconds(int cooldownSeconds) { this.cooldownSeconds = cooldownSeconds; }
    public List<LootEntry> getLootTable() { return lootTable; }

    // ── Save / Load ───────────────────────────────────────────────────────────

    public Map<String, Object> serialize() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("world", location.getWorld().getName());
        map.put("x", location.getBlockX());
        map.put("y", location.getBlockY());
        map.put("z", location.getBlockZ());
        map.put("cooldown", cooldownSeconds);

        List<Map<String, Object>> entries = new ArrayList<>();
        for (LootEntry entry : lootTable) {
            Map<String, Object> e = new LinkedHashMap<>();
            e.put("id", entry.id);
            e.put("display-name", entry.displayName);
            e.put("material", entry.material.name());
            e.put("chance", entry.chance);
            e.put("quantity", entry.quantity);
            entries.add(e);
        }
        map.put("loot", entries);
        return map;
    }

    public static LootBeacon deserialize(Map<?, ?> map) {
        try {
            String worldName = (String) map.get("world");
            int x = toInt(map.get("x"));
            int y = toInt(map.get("y"));
            int z = toInt(map.get("z"));
            int cooldown = map.containsKey("cooldown") ? toInt(map.get("cooldown")) : 30;

            org.bukkit.World w = org.bukkit.Bukkit.getWorld(worldName);
            if (w == null) return null;

            LootBeacon beacon = new LootBeacon(new Location(w, x, y, z), cooldown);

            if (map.containsKey("loot") && map.get("loot") instanceof List<?> lootList) {
                for (Object o : lootList) {
                    if (o instanceof Map<?, ?> em) {
                        String id = (String) em.get("id");
                        String displayName = (String) em.get("display-name");
                        Material mat;
                        try { mat = Material.valueOf(((String) em.get("material")).toUpperCase()); }
                        catch (Exception e) { mat = Material.STONE; }
                        double chance = em.containsKey("chance") ? toDouble(em.get("chance")) : 50.0;
                        int qty = em.containsKey("quantity") ? toInt(em.get("quantity")) : 1;
                        beacon.lootTable.add(new LootEntry(id, displayName, mat, chance, qty));
                    }
                }
            }
            return beacon;
        } catch (Exception e) {
            return null;
        }
    }

    private static int toInt(Object o) {
        if (o instanceof Number n) return n.intValue();
        return Integer.parseInt(o.toString());
    }

    private static double toDouble(Object o) {
        if (o instanceof Number n) return n.doubleValue();
        return Double.parseDouble(o.toString());
    }
}
