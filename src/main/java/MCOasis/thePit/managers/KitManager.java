package MCOasis.thePit.managers;

import MCOasis.thePit.ThePit;
import MCOasis.thePit.models.PitKit;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;

/**
 * Manages per-player kit selection and shared kit-selector armor stands.
 */
public class KitManager {

    private final ThePit plugin;
    private final NamespacedKey standKey;

    /** player UUID → chosen kit id */
    private final Map<UUID, String> playerKits = new HashMap<>();

    /** Live armor stand entities we spawned (entity UUID) */
    private final Set<UUID> spawnedStands = new HashSet<>();

    public KitManager(ThePit plugin) {
        this.plugin = plugin;
        this.standKey = new NamespacedKey(plugin, "kit_stand");
    }

    // ── Player Kit Selection ──────────────────────────────────────────────────

    public String getPlayerKit(UUID uuid) {
        return playerKits.getOrDefault(uuid, firstKitId());
    }

    public void setPlayerKit(UUID uuid, String kitId) {
        playerKits.put(uuid, kitId);
    }

    /** Cycle to the next kit and return the new kit id. */
    public String cycleKit(UUID playerUuid) {
        List<String> ids = new ArrayList<>(plugin.getCfg().getKits().keySet());
        if (ids.isEmpty()) return null;
        String current = getPlayerKit(playerUuid);
        int idx = ids.indexOf(current);
        String next = ids.get((idx + 1) % ids.size());
        setPlayerKit(playerUuid, next);
        return next;
    }

    private String firstKitId() {
        Map<String, PitKit> kits = plugin.getCfg().getKits();
        return kits.isEmpty() ? null : kits.keySet().iterator().next();
    }

    // ── Apply Kit to Player ───────────────────────────────────────────────────

    public void applyKit(Player player) {
        String kitId = getPlayerKit(player.getUniqueId());
        if (kitId == null) return;
        PitKit kit = plugin.getCfg().getKit(kitId);
        if (kit == null) return;

        PlayerInventory inv = player.getInventory();
        inv.clear();
        player.getActivePotionEffects().forEach(pe -> player.removePotionEffect(pe.getType()));

        inv.setHelmet(clone(kit.getHelmet()));
        inv.setChestplate(clone(kit.getChestplate()));
        inv.setLeggings(clone(kit.getLeggings()));
        inv.setBoots(clone(kit.getBoots()));

        // Offhand
        if (kit.getOffhand() != null) {
            inv.setItemInOffHand(kit.getOffhand().clone());
        }

        List<ItemStack> items = kit.getItems();
        for (int i = 0; i < items.size() && i < 9; i++) {
            inv.setItem(i, clone(items.get(i)));
        }
        player.updateInventory();
    }

    // ── Shared Armor Stands ───────────────────────────────────────────────────

    /** Spawn all configured stand locations. Call on enable or after config reload. */
    public void spawnAllStands() {
        removeAllStands();
        for (Location loc : plugin.getCfg().getStandLocations()) {
            spawnStandAt(loc);
        }
    }

    /** Spawn a single shared kit-selector stand. */
    public ArmorStand spawnStandAt(Location location) {
        ArmorStand stand = (ArmorStand) location.getWorld().spawnEntity(location, EntityType.ARMOR_STAND);
        stand.customName(Component.text("Right-click to select kit", TextColor.color(0xFFAA00))
                .decoration(TextDecoration.ITALIC, false));
        stand.setCustomNameVisible(true);
        stand.setGravity(false);
        stand.setInvulnerable(true);
        stand.setVisible(true);
        stand.setCanPickupItems(false);
        stand.setBasePlate(false);
        stand.getPersistentDataContainer().set(standKey, PersistentDataType.BYTE, (byte) 1);

        // Apply the first kit as default display
        PitKit first = plugin.getCfg().getKits().values().stream().findFirst().orElse(null);
        applyKitToStand(stand, first);

        spawnedStands.add(stand.getUniqueId());
        return stand;
    }

    /** Update stand equipment + global name (used for admin preview / initial spawn). */
    public void applyKitToStand(ArmorStand stand, PitKit kit) {
        EntityEquipment eq = stand.getEquipment();
        if (eq == null) return;
        if (kit == null) {
            stand.customName(Component.text("No kits configured", TextColor.color(0xFF5555))
                    .decoration(TextDecoration.ITALIC, false));
            eq.clear();
            return;
        }
        stand.customName(
                Component.text(kit.getDisplayName(), TextColor.color(kit.getNameColor()), TextDecoration.BOLD)
                        .decoration(TextDecoration.ITALIC, false)
        );
        eq.setItemInMainHand(matOrAir(kit.getStandMainHand()));
        eq.setItemInOffHand(matOrAir(kit.getStandOffHand()));
        eq.setHelmet(matOrAir(kit.getStandHelmet()));
        eq.setChestplate(matOrAir(kit.getStandChestplate()));
        eq.setLeggings(matOrAir(kit.getStandLeggings()));
        eq.setBoots(matOrAir(kit.getStandBoots()));
    }

    /**
     * Send a per-player custom name packet to each stand so that player sees
     * their own selected kit name.
     */
    public void updateStandNameForPlayer(Player player, String kitId) {
        PitKit kit = plugin.getCfg().getKit(kitId);
        if (kit == null) return;
        Component name = Component.text(kit.getDisplayName(), TextColor.color(kit.getNameColor()), TextDecoration.BOLD)
                .decoration(TextDecoration.ITALIC, false);
        forEachSpawnedStand(stand -> {
            stand.customName(name);
            applyKitEquipmentOnly(stand, kit);
        });
    }

    /** Reset stand name to the generic prompt for a leaving player. */
    public void resetStandNameForPlayer(Player player) {
        Component generic = Component.text("Right-click to select kit", TextColor.color(0xFFAA00))
                .decoration(TextDecoration.ITALIC, false);
        forEachSpawnedStand(stand -> stand.customName(generic));
    }

    private void applyKitEquipmentOnly(ArmorStand stand, PitKit kit) {
        EntityEquipment eq = stand.getEquipment();
        if (eq == null) return;
        eq.setItemInMainHand(matOrAir(kit.getStandMainHand()));
        eq.setItemInOffHand(matOrAir(kit.getStandOffHand()));
        eq.setHelmet(matOrAir(kit.getStandHelmet()));
        eq.setChestplate(matOrAir(kit.getStandChestplate()));
        eq.setLeggings(matOrAir(kit.getStandLeggings()));
        eq.setBoots(matOrAir(kit.getStandBoots()));
    }

    private void forEachSpawnedStand(java.util.function.Consumer<ArmorStand> action) {
        for (org.bukkit.World w : Bukkit.getWorlds()) {
            for (Entity e : w.getEntities()) {
                if (e instanceof ArmorStand as
                        && as.getPersistentDataContainer().has(standKey, PersistentDataType.BYTE)) {
                    action.accept(as);
                }
            }
        }
    }

    /** Check if an entity is one of our kit stands. */
    public boolean isKitStand(Entity entity) {
        if (!(entity instanceof ArmorStand stand)) return false;
        return stand.getPersistentDataContainer().has(standKey, PersistentDataType.BYTE);
    }

    /** Remove all spawned stands from the world. */
    public void removeAllStands() {
        for (org.bukkit.World w : Bukkit.getWorlds()) {
            for (Entity e : w.getEntities()) {
                if (e instanceof ArmorStand as
                        && as.getPersistentDataContainer().has(standKey, PersistentDataType.BYTE)) {
                    e.remove();
                }
            }
        }
        spawnedStands.clear();
    }

    /** Remove the stand closest to a location (within 2 blocks). */
    public boolean removeStandNear(Location loc) {
        for (Entity e : loc.getWorld().getNearbyEntities(loc, 2, 2, 2)) {
            if (e instanceof ArmorStand as
                    && as.getPersistentDataContainer().has(standKey, PersistentDataType.BYTE)) {
                spawnedStands.remove(e.getUniqueId());
                e.remove();
                return true;
            }
        }
        return false;
    }

    public Set<UUID> getSpawnedStands() { return spawnedStands; }
    public Map<UUID, String> getPlayerKits() { return playerKits; }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private ItemStack matOrAir(Material mat) {
        return mat != null ? new ItemStack(mat) : new ItemStack(Material.AIR);
    }

    private ItemStack clone(ItemStack item) {
        return item != null ? item.clone() : null;
    }
}
