package MCOasis.thePit.listeners;

import MCOasis.thePit.ThePit;
import MCOasis.thePit.managers.LootBeaconManager;
import MCOasis.thePit.managers.MessageManager;
import MCOasis.thePit.models.LootBeacon.LootEntry;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

import static MCOasis.thePit.managers.MessageManager.rainbow;

/**
 * Handles:
 *  1. Loot Beacon item pickup (player walks near floating item)
 *  2. Custom item usage: Dash Pearl, Flame Charge, Freeze Bomb, Surprise Egg
 */
public class LootBeaconListener implements Listener {

    private final ThePit plugin;
    private final LootBeaconManager beaconManager;

    // Custom item PDC keys
    public static final String KEY_CUSTOM = "thepit:custom_item";
    public static final String DASH_PEARL = "dash_pearl";
    public static final String FLAME_CHARGE = "flame_charge";
    public static final String FREEZE_BOMB = "freeze_bomb";
    public static final String SURPRISE_EGG = "surprise_egg";

    // UUID → expiry System.currentTimeMillis() for flame charge
    private final Map<UUID, Long>       flameChargePlayers = new HashMap<>();
    // UUID → the running particle task so we can cancel it explicitly
    private final Map<UUID, BukkitTask> flameChargeTasks   = new HashMap<>();
    // Track friendly mobs from surprise egg
    private final Set<UUID> friendlyMobs = new HashSet<>();

    public LootBeaconListener(ThePit plugin) {
        this.plugin = plugin;
        this.beaconManager = plugin.getLootBeaconManager();
    }

    // ── Beacon Loot Pickup (walk near) ────────────────────────────────────────

    @EventHandler(priority = EventPriority.NORMAL)
    public void onPlayerMove(PlayerMoveEvent event) {
        if (event.getFrom().getBlockX() == event.getTo().getBlockX()
                && event.getFrom().getBlockY() == event.getTo().getBlockY()
                && event.getFrom().getBlockZ() == event.getTo().getBlockZ()) return;

        Player player = event.getPlayer();
        if (!plugin.getArenaListener().isInsideArena(player.getUniqueId())) return;

        // Check nearby entities for beacon items
        for (Entity entity : player.getNearbyEntities(1.5, 1.5, 1.5)) {
            int beaconIndex = beaconManager.getBeaconIndexForItem(entity);
            if (beaconIndex < 0) continue;

            LootEntry entry = beaconManager.collectLoot(player, beaconIndex);
            if (entry == null) {
                // On cooldown
                int remaining = beaconManager.getRemainingCooldown(beaconIndex);
                plugin.getMessages().send(player, "loot.cooldown-message", "seconds", String.valueOf(remaining));
                plugin.getMessages().playSound(player, "loot.cooldown-sound");
                return;
            }

            // Give the item to the player
            ItemStack lootItem = createLootItem(entry);
            if (lootItem != null) {
                player.getInventory().addItem(lootItem);
            }

            plugin.getMessages().send(player, "loot.pickup-message", "item", entry.getDisplayName());
            plugin.getMessages().playSound(player, "loot.pickup-sound");
            return; // Only one per tick
        }
    }

    // ── Custom Item Usage ─────────────────────────────────────────────────────

    @EventHandler(priority = EventPriority.HIGH)
    public void onCustomItemUse(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;

        Player player = event.getPlayer();
        ItemStack item = event.getItem();
        if (item == null || !item.hasItemMeta()) return;

        String customId = item.getItemMeta().getPersistentDataContainer()
                .get(NamespacedKey.fromString(KEY_CUSTOM), PersistentDataType.STRING);
        if (customId == null) return;

        if (!plugin.getArenaListener().isInsideArena(player.getUniqueId())) return;

        event.setCancelled(true);

        // Consume one item
        if (item.getAmount() > 1) {
            item.setAmount(item.getAmount() - 1);
        } else {
            player.getInventory().setItemInMainHand(null);
        }

        switch (customId) {
            case DASH_PEARL -> useDashPearl(player);
            case FLAME_CHARGE -> useFlameCharge(player);
            case FREEZE_BOMB -> useFreezeBomb(player);
            case SURPRISE_EGG -> useSurpriseEgg(player);
        }
    }

    // ── Clean up flame charge when player quits or leaves arena ───────────────

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        clearFlameCharge(event.getPlayer().getUniqueId());
    }

    /** Call this from ArenaListener / DeathListener when a player exits the arena. */
    public void clearFlameCharge(UUID uuid) {
        flameChargePlayers.remove(uuid);
        BukkitTask task = flameChargeTasks.remove(uuid);
        if (task != null) task.cancel();
    }

    // ── Dash Pearl: shoot forward dash ────────────────────────────────────────

    private void useDashPearl(Player player) {
        Vector dir = player.getLocation().getDirection().normalize().multiply(2.5);
        dir.setY(Math.max(dir.getY(), 0.3)); // slight upward so you don't smash into ground
        player.setVelocity(dir);
        player.setFallDistance(0f);

        plugin.getMessages().playSound(player, "custom-items.dash-pearl-use-sound");

        // Particle trail
        new BukkitRunnable() {
            int ticks = 0;
            @Override
            public void run() {
                if (ticks++ > 10 || !player.isOnline()) { cancel(); return; }
                player.getWorld().spawnParticle(Particle.PORTAL, player.getLocation(), 15, 0.3, 0.3, 0.3, 0.05);
                player.setFallDistance(0f);
            }
        }.runTaskTimer(plugin, 0L, 1L);

        player.sendMessage(Component.text("  ", TextColor.color(0x555555))
                .append(rainbow("✦ Dash Pearl"))
                .append(Component.text(" activated!", TextColor.color(0xAAAAAA))));
    }

    // ── Flame Charge: next melee hits ignite for 4s ───────────────────────────

    private void useFlameCharge(Player player) {
        UUID uuid = player.getUniqueId();

        // Cancel any existing flame-charge task for this player FIRST
        BukkitTask oldTask = flameChargeTasks.remove(uuid);
        if (oldTask != null) oldTask.cancel();

        // Active for 4 seconds (80 ticks) — matches the item description
        long expiry = System.currentTimeMillis() + 4000;
        flameChargePlayers.put(uuid, expiry);

        plugin.getMessages().playSound(player, "custom-items.flame-charge-activate-sound");

        // Particle aura — task holds a reference so we can cancel it cleanly
        BukkitTask task = new BukkitRunnable() {
            @Override public void run() {
                Long stored = flameChargePlayers.get(uuid);
                if (!player.isOnline() || stored == null || System.currentTimeMillis() > stored) {
                    flameChargePlayers.remove(uuid);
                    flameChargeTasks.remove(uuid);
                    cancel();
                    return;
                }
                player.getWorld().spawnParticle(Particle.FLAME,
                        player.getLocation().add(0, 1, 0), 5, 0.3, 0.5, 0.3, 0.02);
            }
        }.runTaskTimer(plugin, 0L, 5L);

        flameChargeTasks.put(uuid, task);

        player.sendMessage(Component.text("  ", TextColor.color(0x555555))
                .append(rainbow("✦ Flame Charge"))
                .append(Component.text(" — melee hits ignite enemies for ", TextColor.color(0xAAAAAA)))
                .append(Component.text("4s", TextColor.color(0xFF6600), TextDecoration.BOLD))
                .append(Component.text("!", TextColor.color(0xAAAAAA))));
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onMeleeHit(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player attacker)) return;
        if (!(event.getEntity() instanceof Player victim)) return;

        Long expiry = flameChargePlayers.get(attacker.getUniqueId());
        if (expiry == null) return;
        if (System.currentTimeMillis() > expiry) {
            clearFlameCharge(attacker.getUniqueId());
            return;
        }

        victim.setFireTicks(80); // 4 seconds
        attacker.getWorld().spawnParticle(Particle.FLAME,
                victim.getLocation().add(0, 1, 0), 20, 0.3, 0.5, 0.3, 0.05);
    }

    // ── Freeze Bomb: AoE snowball that slows + roots ──────────────────────────

    private void useFreezeBomb(Player player) {
        Snowball snowball = player.launchProjectile(Snowball.class);
        snowball.setVelocity(player.getLocation().getDirection().multiply(1.5));
        snowball.getPersistentDataContainer().set(
                NamespacedKey.fromString("thepit:freeze_bomb_proj"),
                PersistentDataType.BYTE, (byte) 1);

        plugin.getMessages().playSound(player, "custom-items.freeze-bomb-throw-sound");

        player.sendMessage(Component.text("  ", TextColor.color(0x555555))
                .append(rainbow("✦ Freeze Bomb"))
                .append(Component.text(" thrown!", TextColor.color(0xAAAAAA))));
    }

    @EventHandler
    public void onFreezeBombHit(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof Snowball snowball)) return;
        if (!snowball.getPersistentDataContainer().has(
                NamespacedKey.fromString("thepit:freeze_bomb_proj"), PersistentDataType.BYTE)) return;

        Location hit = snowball.getLocation();
        World world = hit.getWorld();

        // AoE effect: 4 block radius
        world.spawnParticle(Particle.SNOWFLAKE, hit, 60, 2, 1, 2, 0.1);

        for (Entity e : world.getNearbyEntities(hit, 4, 3, 4)) {
            if (!(e instanceof Player victim)) continue;
            if (snowball.getShooter() instanceof Player shooter && victim.equals(shooter)) continue;

            victim.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS,    60,  2, false, true,  true));
            victim.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST,  40, 128, false, false, false));
            victim.setFreezeTicks(60); // frost visual

            for (Player nearby : world.getPlayers()) {
                if (nearby.getLocation().distanceSquared(hit) < 400) {
                    plugin.getMessages().playSound(nearby, "custom-items.freeze-bomb-hit-sound");
                }
            }
        }
    }

    // ── Surprise Egg: spawn a friendly mob ────────────────────────────────────

    private static final NamespacedKey KEY_EGG_OWNER = NamespacedKey.fromString("thepit:egg_owner");

    private void useSurpriseEgg(Player player) {
        List<EntityType> mobs = plugin.getCfg().getSurpriseEggMobs();
        if (mobs.isEmpty()) {
            mobs = List.of(EntityType.WOLF, EntityType.IRON_GOLEM, EntityType.BEE,
                    EntityType.LLAMA, EntityType.FOX, EntityType.POLAR_BEAR);
        }
        EntityType mobType = mobs.get(ThreadLocalRandom.current().nextInt(mobs.size()));

        Location spawnLoc = player.getLocation().clone().add(
                player.getLocation().getDirection().normalize().multiply(2));
        spawnLoc.setY(player.getLocation().getY());

        Entity mob = player.getWorld().spawnEntity(spawnLoc, mobType);
        friendlyMobs.add(mob.getUniqueId());

        // Tag with owner UUID so DeathListener can credit kills
        mob.getPersistentDataContainer().set(KEY_EGG_OWNER, PersistentDataType.STRING,
                player.getUniqueId().toString());

        if (mob instanceof Mob m) {
            // Strip ALL equipment — skeletons spawn with enchanted bows,
            // zombies with swords, etc. This prevents instant kills.
            org.bukkit.inventory.EntityEquipment eq = m.getEquipment();
            if (eq != null) {
                eq.setItemInMainHand(null);
                eq.setItemInOffHand(null);
                eq.setHelmet(null);
                eq.setChestplate(null);
                eq.setLeggings(null);
                eq.setBoots(null);
                eq.setItemInMainHandDropChance(0f);
                eq.setItemInOffHandDropChance(0f);
                eq.setHelmetDropChance(0f);
                eq.setChestplateDropChance(0f);
                eq.setLeggingsDropChance(0f);
                eq.setBootsDropChance(0f);
            }

            // Wolves: tame so they follow/protect owner
            if (mob instanceof Wolf wolf) {
                wolf.setTamed(true);
                wolf.setOwner(player);
                wolf.setAngry(true);
            }

            // Target the nearest enemy player immediately
            retargetMob(m, player);
        }

        // Custom name
        mob.customName(Component.text(player.getName() + "'s ", TextColor.color(0xAAAAAA))
                .append(Component.text(formatMobName(mobType), TextColor.color(0x55FF55), TextDecoration.BOLD))
                .decoration(TextDecoration.ITALIC, false));
        mob.setCustomNameVisible(true);

        plugin.getMessages().playSound(player, "custom-items.surprise-egg-use-sound");
        player.sendMessage(Component.text("  ", TextColor.color(0x555555))
                .append(rainbow("✦ Surprise Egg"))
                .append(Component.text(" — spawned a ", TextColor.color(0xAAAAAA)))
                .append(Component.text(formatMobName(mobType), TextColor.color(0x55FF55), TextDecoration.BOLD))
                .append(Component.text("!", TextColor.color(0xAAAAAA))));

        // Remove after 15 seconds
        UUID mobUUID = mob.getUniqueId();
        new BukkitRunnable() {
            @Override public void run() {
                friendlyMobs.remove(mobUUID);
                for (World w : Bukkit.getWorlds()) {
                    for (Entity e : w.getEntities()) {
                        if (e.getUniqueId().equals(mobUUID)) {
                            e.getWorld().spawnParticle(Particle.CLOUD, e.getLocation(), 15, 0.5, 0.5, 0.5, 0.05);
                            e.remove();
                            return;
                        }
                    }
                }
            }
        }.runTaskLater(plugin, 300L);
    }

    /**
     * Prevent egg mobs from targeting or damaging their own owner.
     * Runs every time a mob picks a new target or deals damage.
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEggMobTarget(org.bukkit.event.entity.EntityTargetLivingEntityEvent event) {
        if (!friendlyMobs.contains(event.getEntity().getUniqueId())) return;
        if (!(event.getTarget() instanceof Player target)) return;
        if (!(event.getEntity() instanceof Mob mob)) return;

        UUID ownerUUID = getOwnerUUID(mob);
        if (ownerUUID == null) return;

        if (target.getUniqueId().equals(ownerUUID)) {
            // Block targeting the owner — redirect to nearest enemy
            event.setCancelled(true);
            retargetMob(mob, plugin.getServer().getPlayer(ownerUUID));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEggMobDamage(EntityDamageByEntityEvent event) {
        // Block egg mob from damaging its own owner (direct hit + projectile)
        Entity damager = event.getDamager();
        UUID mobUUID = null;
        Mob mob = null;

        if (damager instanceof Mob m && friendlyMobs.contains(m.getUniqueId())) {
            mobUUID = m.getUniqueId();
            mob = m;
        } else if (damager instanceof Projectile proj
                && proj.getShooter() instanceof Mob m
                && friendlyMobs.contains(m.getUniqueId())) {
            mobUUID = m.getUniqueId();
            mob = m;
        }

        if (mob == null) return;
        if (!(event.getEntity() instanceof Player victim)) return;

        UUID ownerUUID = getOwnerUUID(mob);
        if (ownerUUID != null && victim.getUniqueId().equals(ownerUUID)) {
            event.setCancelled(true);
            retargetMob(mob, plugin.getServer().getPlayer(ownerUUID));
        }
    }

    /** Sets the mob's target to the nearest arena player that is NOT the owner. */
    private void retargetMob(Mob mob, Player owner) {
        Player nearest = null;
        double best = Double.MAX_VALUE;
        for (Player p : mob.getWorld().getPlayers()) {
            if (owner != null && p.getUniqueId().equals(owner.getUniqueId())) continue;
            if (!plugin.getArenaListener().isInsideArena(p.getUniqueId())) continue;
            double d = p.getLocation().distanceSquared(mob.getLocation());
            if (d < best) { best = d; nearest = p; }
        }
        mob.setTarget(nearest); // null clears the target if no enemy found
    }

    private UUID getOwnerUUID(Mob mob) {
        String raw = mob.getPersistentDataContainer()
                .get(KEY_EGG_OWNER, PersistentDataType.STRING);
        if (raw == null) return null;
        try { return UUID.fromString(raw); } catch (Exception e) { return null; }
    }

    // ── Create custom loot items ──────────────────────────────────────────────

    public static ItemStack createLootItem(LootEntry entry) {
        if (entry == null) return null;
        ItemStack base = switch (entry.getId()) {
            case DASH_PEARL   -> createDashPearl();
            case FLAME_CHARGE -> createFlameChargeItem();
            case FREEZE_BOMB  -> createFreezeBombItem();
            case SURPRISE_EGG -> createSurpriseEggItem();
            default -> {
                ItemStack item = new ItemStack(entry.getMaterial());
                ItemMeta meta = item.getItemMeta();
                meta.displayName(Component.text(entry.getDisplayName(),
                        TextColor.color(0xFFFF55), TextDecoration.BOLD)
                        .decoration(TextDecoration.ITALIC, false));
                item.setItemMeta(meta);
                yield item;
            }
        };
        // Apply quantity
        if (base != null && entry.getQuantity() > 1) {
            base.setAmount(Math.min(entry.getQuantity(), base.getMaxStackSize()));
        }
        return base;
    }

    public static ItemStack createDashPearl() {
        ItemStack item = new ItemStack(Material.ENDER_PEARL);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(rainbow("Dash Pearl").decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(
                Component.empty(),
                Component.text("  Propels you forward in a burst", TextColor.color(0xAAAAAA)).decoration(TextDecoration.ITALIC, false),
                Component.text("  of speed. Hold on tight!",        TextColor.color(0xAAAAAA)).decoration(TextDecoration.ITALIC, false),
                Component.empty(),
                Component.text("  Right-Click ", TextColor.color(0xFFFF55), TextDecoration.BOLD)
                        .append(Component.text("to use", TextColor.color(0x888888))).decoration(TextDecoration.ITALIC, false)
        ));
        meta.getPersistentDataContainer().set(NamespacedKey.fromString(KEY_CUSTOM), PersistentDataType.STRING, DASH_PEARL);
        item.setItemMeta(meta);
        return item;
    }

    public static ItemStack createFlameChargeItem() {
        ItemStack item = new ItemStack(Material.FIRE_CHARGE);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(rainbow("Flame Charge").decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(
                Component.empty(),
                Component.text("  Your melee hits ignite enemies", TextColor.color(0xAAAAAA)).decoration(TextDecoration.ITALIC, false),
                Component.text("  for 4 seconds. Burns bright!",  TextColor.color(0xAAAAAA)).decoration(TextDecoration.ITALIC, false),
                Component.empty(),
                Component.text("  Right-Click ", TextColor.color(0xFFFF55), TextDecoration.BOLD)
                        .append(Component.text("to activate", TextColor.color(0x888888))).decoration(TextDecoration.ITALIC, false)
        ));
        meta.getPersistentDataContainer().set(NamespacedKey.fromString(KEY_CUSTOM), PersistentDataType.STRING, FLAME_CHARGE);
        item.setItemMeta(meta);
        return item;
    }

    public static ItemStack createFreezeBombItem() {
        ItemStack item = new ItemStack(Material.SNOWBALL);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(rainbow("Freeze Bomb").decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(
                Component.empty(),
                Component.text("  Throw an AoE snowball that", TextColor.color(0xAAAAAA)).decoration(TextDecoration.ITALIC, false),
                Component.text("  slows and roots enemies.",   TextColor.color(0xAAAAAA)).decoration(TextDecoration.ITALIC, false),
                Component.empty(),
                Component.text("  Right-Click ", TextColor.color(0xFFFF55), TextDecoration.BOLD)
                        .append(Component.text("to throw", TextColor.color(0x888888))).decoration(TextDecoration.ITALIC, false)
        ));
        meta.getPersistentDataContainer().set(NamespacedKey.fromString(KEY_CUSTOM), PersistentDataType.STRING, FREEZE_BOMB);
        item.setItemMeta(meta);
        return item;
    }

    public static ItemStack createSurpriseEggItem() {
        ItemStack item = new ItemStack(Material.GHAST_SPAWN_EGG);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(rainbow("Surprise Egg").decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(
                Component.empty(),
                Component.text("  Spawns a random friendly mob",    TextColor.color(0xAAAAAA)).decoration(TextDecoration.ITALIC, false),
                Component.text("  to fight by your side for 15s.", TextColor.color(0xAAAAAA)).decoration(TextDecoration.ITALIC, false),
                Component.empty(),
                Component.text("  Right-Click ", TextColor.color(0xFFFF55), TextDecoration.BOLD)
                        .append(Component.text("to summon", TextColor.color(0x888888))).decoration(TextDecoration.ITALIC, false)
        ));
        meta.getPersistentDataContainer().set(NamespacedKey.fromString(KEY_CUSTOM), PersistentDataType.STRING, SURPRISE_EGG);
        item.setItemMeta(meta);
        return item;
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private String formatMobName(EntityType type) {
        String name = type.name().toLowerCase().replace('_', ' ');
        StringBuilder sb = new StringBuilder();
        for (String word : name.split(" ")) {
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return sb.toString();
    }

    public boolean isFriendlyMob(UUID uuid) { return friendlyMobs.contains(uuid); }
    public Map<UUID, Long> getFlameChargePlayers() { return flameChargePlayers; }
}
