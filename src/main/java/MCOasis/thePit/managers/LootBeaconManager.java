package MCOasis.thePit.managers;

import MCOasis.thePit.ThePit;
import MCOasis.thePit.models.LootBeacon;
import MCOasis.thePit.models.LootBeacon.LootEntry;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.*;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Manages Loot Beacons: spawns hovering items above beacon blocks with holograms,
 * handles cooldowns, and rolls loot based on chances.
 */
public class LootBeaconManager {

    private final ThePit plugin;
    private final NamespacedKey beaconItemKey;
    private final NamespacedKey beaconHoloKey;
    private final NamespacedKey beaconCooldownHoloKey;

    /** beacon index → currently active Item entity UUID (null if on cooldown) */
    private final Map<Integer, UUID> activeItems = new HashMap<>();
    /** beacon index → hologram ArmorStand UUID */
    private final Map<Integer, UUID> activeHolograms = new HashMap<>();
    /** beacon index → cooldown hologram ArmorStand UUID */
    private final Map<Integer, UUID> cooldownHolograms = new HashMap<>();
    /** beacon index → remaining cooldown seconds */
    private final Map<Integer, Integer> cooldowns = new HashMap<>();
    /** beacon index → the LootEntry currently displayed */
    private final Map<Integer, LootEntry> currentLoot = new HashMap<>();

    /**
     * Grace period tracker: when a beacon entity is first noticed missing,
     * it records the tick count. Only after GRACE_TICKS consecutive misses
     * do it actually respawns. This prevents rapid respawn loops when chunks
     * are loading/unloading.
     */
    private final Map<Integer, Integer> missingGraceTicks = new HashMap<>();
    private static final int GRACE_TICKS = 5; // 5 seconds grace before respawn

    private BukkitRunnable tickTask;

    public LootBeaconManager(ThePit plugin) {
        this.plugin = plugin;
        this.beaconItemKey         = new NamespacedKey(plugin, "beacon_loot_item");
        this.beaconHoloKey         = new NamespacedKey(plugin, "beacon_hologram");
        this.beaconCooldownHoloKey = new NamespacedKey(plugin, "beacon_cooldown_hologram");
    }

    // ── Start / Stop ──────────────────────────────────────────────────────────

    public void start() {
        removeAllEntities(); // full purge on start — catches orphans from restarts
        List<LootBeacon> beacons = plugin.getCfg().getLootBeacons();
        for (int i = 0; i < beacons.size(); i++) {
            spawnBeacon(i, beacons.get(i));
        }
        tickTask = new BukkitRunnable() {
            @Override
            public void run() {
                tickCooldowns();
                healthCheckBeacons();
            }
        };
        tickTask.runTaskTimer(plugin, 20L, 20L);
    }

    public void stop() {
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
        removeAllEntities();
    }

    public void reload() {
        stop();
        start();
    }

    // ── Spawn a beacon's floating item ────────────────────────────────────────

    private void spawnBeacon(int index, LootBeacon beacon) {
        if (beacon.getLootTable().isEmpty()) return;
        LootEntry entry = rollLoot(beacon);
        if (entry == null) return;
        currentLoot.put(index, entry);

        Location loc = beacon.getLocation().clone().add(0.5, 1.5, 0.5);
        World world = loc.getWorld();
        if (world == null) return;

        // Ensure the chunk is loaded
        Chunk chunk = loc.getChunk();
        chunk.setForceLoaded(true);
        chunk.load(true);

        // Spawn floating item
        Item item = world.dropItem(loc, new ItemStack(entry.getMaterial()));
        item.setPickupDelay(Integer.MAX_VALUE);
        item.setGravity(false);
        item.setVelocity(new Vector(0, 0, 0));
        item.setInvulnerable(true);
        item.setCustomNameVisible(false);
        item.getPersistentDataContainer().set(beaconItemKey, PersistentDataType.INTEGER, index);
        activeItems.put(index, item.getUniqueId());

        // Spawn hologram above
        Location holoLoc = loc.clone().add(0, 0.6, 0);
        ArmorStand holo = (ArmorStand) world.spawnEntity(holoLoc, EntityType.ARMOR_STAND);
        holo.setVisible(false);
        holo.setGravity(false);
        holo.setInvulnerable(true);
        holo.setMarker(true);
        holo.setCustomNameVisible(true);
        holo.customName(
                Component.text(entry.getDisplayName(), TextColor.color(0xFFFF55), TextDecoration.BOLD)
                        .decoration(TextDecoration.ITALIC, false)
        );
        holo.getPersistentDataContainer().set(beaconHoloKey, PersistentDataType.INTEGER, index);
        activeHolograms.put(index, holo.getUniqueId());

        // Clear grace counter — beacon is healthy
        missingGraceTicks.remove(index);
    }

    // ── Health-check: re-spawn beacons whose entities went missing ────────────

    private void healthCheckBeacons() {
        List<LootBeacon> beacons = plugin.getCfg().getLootBeacons();
        for (int i = 0; i < beacons.size(); i++) {

            if (cooldowns.containsKey(i)) {
                // On cooldown — no item should exist; clean up stale holo UUID if needed
                UUID holoUUID = activeHolograms.remove(i);
                if (holoUUID != null) removeEntityByUUID(holoUUID, beacons.get(i).getLocation().getWorld());
                missingGraceTicks.remove(i);
                continue;
            }

            World beaconWorld = beacons.get(i).getLocation().getWorld();
            if (beaconWorld == null) continue;

            UUID itemUUID = activeItems.get(i);
            boolean itemAlive = itemUUID != null && isEntityAlive(itemUUID, beaconWorld);

            UUID holoUUID = activeHolograms.get(i);
            boolean holoAlive = holoUUID != null && isEntityAlive(holoUUID, beaconWorld);

            if (!itemAlive || !holoAlive) {
                // Increment grace counter
                int grace = missingGraceTicks.getOrDefault(i, 0) + 1;
                missingGraceTicks.put(i, grace);

                if (grace < GRACE_TICKS) {
                    continue; // Wait before respawning — entity may just be in a loading chunk
                }

                // Grace period exceeded — clean up and respawn silently
                if (itemUUID != null) { removeEntityByUUID(itemUUID, beaconWorld); activeItems.remove(i); }
                if (holoUUID != null) { removeEntityByUUID(holoUUID, beaconWorld); activeHolograms.remove(i); }
                removeCooldownHolo(i, beaconWorld);
                currentLoot.remove(i);
                missingGraceTicks.remove(i);

                // No console log — just respawn quietly
                spawnBeacon(i, beacons.get(i));
            } else {
                // Beacon is healthy — reset grace counter
                missingGraceTicks.remove(i);
            }
        }
    }

    /**
     * Returns true if an entity with the given UUID is loaded and not dead.
     */
    private boolean isEntityAlive(UUID uuid, World world) {
        if (world == null) return false;
        Entity e = world.getEntity(uuid);
        return e != null && !e.isDead();
    }

    /**
     * World-scan to remove orphan item-name hologram ArmorStands for a given
     * beacon index. Only called during full reload / stop, NOT during tick checks.
     */
    private void purgeOrphanItemHolos(int index, World world) {
        if (world == null) return;
        for (Entity e : world.getEntities()) {
            if (!(e instanceof ArmorStand as)) continue;
            Integer stored = as.getPersistentDataContainer()
                    .get(beaconHoloKey, PersistentDataType.INTEGER);
            if (stored != null && stored == index && !as.isDead()) {
                as.remove();
            }
        }
    }

    // ── Cooldown tick ─────────────────────────────────────────────────────────

    private void tickCooldowns() {
        List<LootBeacon> beacons = plugin.getCfg().getLootBeacons();
        for (Iterator<Map.Entry<Integer, Integer>> it = cooldowns.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Integer> entry = it.next();
            int index = entry.getKey();
            int remaining = entry.getValue() - 1;

            if (remaining <= 0) {
                it.remove();
                World beaconWorld = index < beacons.size() ? beacons.get(index).getLocation().getWorld() : null;
                removeCooldownHolo(index, beaconWorld);
                if (index < beacons.size()) {
                    spawnBeacon(index, beacons.get(index));
                    Location loc = beacons.get(index).getLocation().clone().add(0.5, 1.5, 0.5);
                    if (loc.getWorld() != null) {
                        for (Player p : loc.getWorld().getPlayers()) {
                            if (p.getLocation().distanceSquared(loc) < 400) {
                                plugin.getMessages().playSound(p, "loot.respawn-sound");
                            }
                        }
                    }
                }
            } else {
                entry.setValue(remaining);
                updateCooldownHolo(index, remaining, index < beacons.size() ? beacons.get(index) : null);
            }
        }
    }

    // ── Player picks up loot ──────────────────────────────────────────────────

    public int getBeaconIndexForItem(Entity entity) {
        if (!(entity instanceof Item item)) return -1;
        if (item.isDead()) return -1;
        if (!item.getPersistentDataContainer().has(beaconItemKey, PersistentDataType.INTEGER)) return -1;
        return item.getPersistentDataContainer().get(beaconItemKey, PersistentDataType.INTEGER);
    }

    public LootEntry collectLoot(Player player, int beaconIndex) {
        if (cooldowns.containsKey(beaconIndex)) return null;
        List<LootBeacon> beacons = plugin.getCfg().getLootBeacons();
        if (beaconIndex >= beacons.size()) return null;

        LootEntry entry = currentLoot.get(beaconIndex);
        if (entry == null) return null;

        World beaconWorld = beacons.get(beaconIndex).getLocation().getWorld();

        // Remove item entity
        removeItemEntity(beaconIndex, beaconWorld);
        // Remove hologram
        removeHologram(beaconIndex, beaconWorld);

        // Start cooldown
        LootBeacon beacon = beacons.get(beaconIndex);
        cooldowns.put(beaconIndex, beacon.getCooldownSeconds());
        spawnCooldownHolo(beaconIndex, beacon);

        currentLoot.remove(beaconIndex);
        missingGraceTicks.remove(beaconIndex);
        return entry;
    }

    public int getRemainingCooldown(int beaconIndex) {
        return cooldowns.getOrDefault(beaconIndex, 0);
    }

    // ── Cooldown hologram ─────────────────────────────────────────────────────

    private void spawnCooldownHolo(int index, LootBeacon beacon) {
        World beaconWorld = beacon.getLocation().getWorld();
        removeHologram(index, beaconWorld);

        Location loc = beacon.getLocation().clone().add(0.5, 2.0, 0.5);
        World world = loc.getWorld();
        if (world == null) return;

        loc.getChunk().setForceLoaded(true);
        loc.getChunk().load(true);

        ArmorStand holo = (ArmorStand) world.spawnEntity(loc, EntityType.ARMOR_STAND);
        holo.setVisible(false);
        holo.setGravity(false);
        holo.setInvulnerable(true);
        holo.setMarker(true);
        holo.setCustomNameVisible(true);
        holo.customName(cooldownText(beacon.getCooldownSeconds()));
        holo.getPersistentDataContainer().set(beaconCooldownHoloKey, PersistentDataType.INTEGER, index);
        cooldownHolograms.put(index, holo.getUniqueId());
    }

    private void updateCooldownHolo(int index, int seconds, LootBeacon beacon) {
        UUID uuid = cooldownHolograms.get(index);
        if (uuid != null && beacon != null) {
            World w = beacon.getLocation().getWorld();
            if (w != null) {
                Entity e = w.getEntity(uuid);
                if (e instanceof ArmorStand as && !as.isDead()) {
                    as.customName(cooldownText(seconds));
                    return;
                }
            }
        }
        // Holo went missing — re-create it silently
        if (beacon != null) {
            cooldownHolograms.remove(index);
            spawnCooldownHolo(index, beacon);
            // Update text to real remaining value
            UUID newUuid = cooldownHolograms.get(index);
            if (newUuid != null && beacon.getLocation().getWorld() != null) {
                Entity e = beacon.getLocation().getWorld().getEntity(newUuid);
                if (e instanceof ArmorStand as && !as.isDead()) {
                    as.customName(cooldownText(seconds));
                }
            }
        }
    }

    private Component cooldownText(int seconds) {
        return Component.text("⏳ ", TextColor.color(0x888888))
                .append(Component.text(seconds + "s", TextColor.color(0xFF8800), TextDecoration.BOLD))
                .decoration(TextDecoration.ITALIC, false);
    }

    private void removeCooldownHolo(int index, World world) {
        UUID uuid = cooldownHolograms.remove(index);
        if (uuid == null) return;
        removeEntityByUUID(uuid, world);
    }

    // ── Entity cleanup ────────────────────────────────────────────────────────

    private void removeItemEntity(int index, World world) {
        UUID uuid = activeItems.remove(index);
        if (uuid == null) return;
        removeEntityByUUID(uuid, world);
    }

    private void removeHologram(int index, World world) {
        UUID uuid = activeHolograms.remove(index);
        if (uuid != null) removeEntityByUUID(uuid, world);
        // Also purge orphans in the beacon's world
        purgeOrphanItemHolos(index, world);
    }

    private void removeEntityByUUID(UUID uuid, World preferredWorld) {
        // Try the preferred world first (fast path)
        if (preferredWorld != null) {
            Entity e = preferredWorld.getEntity(uuid);
            if (e != null && !e.isDead()) {
                e.remove();
                return;
            }
        }
        // Fallback: scan all worlds (rare)
        for (World w : Bukkit.getWorlds()) {
            if (w.equals(preferredWorld)) continue;
            Entity e = w.getEntity(uuid);
            if (e != null && !e.isDead()) {
                e.remove();
                return;
            }
        }
    }

    public void removeAllEntities() {
        // Full PDC scan to catch any stragglers — only called on start/stop/reload
        for (World w : Bukkit.getWorlds()) {
            for (Entity e : w.getEntities()) {
                if (e instanceof Item item && item.getPersistentDataContainer().has(beaconItemKey, PersistentDataType.INTEGER)) {
                    e.remove();
                }
                if (e instanceof ArmorStand as) {
                    if (as.getPersistentDataContainer().has(beaconHoloKey, PersistentDataType.INTEGER)
                            || as.getPersistentDataContainer().has(beaconCooldownHoloKey, PersistentDataType.INTEGER)) {
                        as.remove();
                    }
                }
            }
        }
        activeItems.clear();
        activeHolograms.clear();
        cooldownHolograms.clear();
        cooldowns.clear();
        currentLoot.clear();
        missingGraceTicks.clear();
    }

    // ── Loot rolling ──────────────────────────────────────────────────────────

    private LootEntry rollLoot(LootBeacon beacon) {
        List<LootEntry> table = beacon.getLootTable();
        if (table.isEmpty()) return null;
        double total = table.stream().mapToDouble(LootEntry::getChance).sum();
        if (total <= 0) return table.get(0);
        double roll = ThreadLocalRandom.current().nextDouble(total);
        double cumulative = 0;
        for (LootEntry entry : table) {
            cumulative += entry.getChance();
            if (roll < cumulative) return entry;
        }
        return table.get(table.size() - 1);
    }

    public NamespacedKey getBeaconItemKey() { return beaconItemKey; }
}
