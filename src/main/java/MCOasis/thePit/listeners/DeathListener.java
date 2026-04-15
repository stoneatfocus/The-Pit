package MCOasis.thePit.listeners;

import MCOasis.thePit.ThePit;
import MCOasis.thePit.managers.ConfigManager;
import MCOasis.thePit.managers.KitManager;
import MCOasis.thePit.managers.MessageManager;
import MCOasis.thePit.managers.StatsManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.*;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.*;
import org.bukkit.persistence.PersistentDataType;

import java.util.UUID;

import static MCOasis.thePit.commands.PitCommand.*;

public class DeathListener implements Listener {

    private final ThePit plugin;
    private final ConfigManager cfg;
    private final KitManager kitManager;
    private final StatsManager stats;
    private final ArenaListener arenaListener;

    /** Players currently being respawned — suppress arena leave/enter during teleport */
    private final java.util.Set<java.util.UUID> respawning = new java.util.HashSet<>();

    public DeathListener(ThePit plugin, ArenaListener arenaListener) {
        this.plugin = plugin;
        this.cfg = plugin.getCfg();
        this.kitManager = plugin.getKitManager();
        this.stats = plugin.getStats();
        this.arenaListener = arenaListener;
    }

    /**
     * Intercept fatal damage for arena players — cancel the death entirely,
     * skip the death screen, and handle respawn manually.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (!arenaListener.isInsideArena(player.getUniqueId())) return;
        if (plugin.getCfg().isEditMode(player.getUniqueId())) return;

        double finalDamage = event.getFinalDamage();
        if (player.getHealth() - finalDamage > 0) return;

        // Lethal hit — cancel and handle "death" ourselves
        event.setCancelled(true);

        Player killer = null;
        if (event instanceof EntityDamageByEntityEvent ede) {
            Entity damager = ede.getDamager();
            if (damager instanceof Player k) {
                killer = k;
            } else if (damager instanceof Projectile proj && proj.getShooter() instanceof Player k) {
                // Arrow/projectile shot by a player
                killer = k;
            } else if (damager instanceof org.bukkit.entity.Mob mob) {
                // Surprise egg mob — find its owner by PDC
                UUID ownerUUID = null;
                if (mob.getPersistentDataContainer().has(
                        new NamespacedKey(plugin, "egg_owner"), PersistentDataType.STRING)) {
                    try {
                        ownerUUID = UUID.fromString(mob.getPersistentDataContainer()
                                .get(new NamespacedKey(plugin, "egg_owner"), PersistentDataType.STRING));
                    } catch (Exception ignored) {}
                }
                if (ownerUUID != null) {
                    killer = plugin.getServer().getPlayer(ownerUUID);
                }
            }
        }

        // Stats
        stats.addDeath(player.getUniqueId());
        MessageManager msg = plugin.getMessages();

        if (killer != null && killer != player) {
            stats.addKill(killer.getUniqueId());
            int ks = stats.getStreak(killer.getUniqueId());
            msg.send(killer, "death.kill-message",
                    "victim", player.getName(),
                    "streak", String.valueOf(ks));
            msg.playSound(killer, "death.kill-sound");
            double maxHp = killer.getAttribute(Attribute.GENERIC_MAX_HEALTH).getValue();
            killer.setHealth(Math.min(killer.getHealth() + 4.0, maxHp));
        }

        // ── Reset FIRST before any teleport ──────────────────────────────────
        double maxHealth = player.getAttribute(Attribute.GENERIC_MAX_HEALTH).getValue();
        player.setHealth(maxHealth);
        player.setFoodLevel(20);
        player.setSaturation(20f);
        player.setFireTicks(0);
        player.setFallDistance(0f);
        player.getActivePotionEffects().forEach(pe -> player.removePotionEffect(pe.getType()));
        plugin.getLootBeaconListener().clearFlameCharge(player.getUniqueId());

        // Mark as respawning so PlayerMoveEvent ignores this teleport
        respawning.add(player.getUniqueId());

        // ── Teleport AFTER health is restored ────────────────────────────────
        Location respawn = cfg.getRespawnPoint();
        if (respawn != null) {
            player.teleport(respawn);
        }

        // Ensure fall distance is zeroed after teleport too
        player.setFallDistance(0f);

        respawning.remove(player.getUniqueId());

        // Re-apply kit (keep player in insidePlayers)
        arenaListener.removePlayer(player.getUniqueId());
        arenaListener.getInsidePlayers().add(player.getUniqueId());
        kitManager.applyKit(player);
        kitManager.updateStandNameForPlayer(player, kitManager.getPlayerKit(player.getUniqueId()));

        // Taunt
        msg.sendRandom(player, "death.taunts", "death.taunt-prefix", "death.taunt-color");
        msg.playSound(player, "death.death-sound-1");
        msg.playSound(player, "death.death-sound-2");

        String kitId = kitManager.getPlayerKit(player.getUniqueId());
        String kitName = plugin.getCfg().getKit(kitId) != null
                ? plugin.getCfg().getKit(kitId).getDisplayName() : "None";
        player.showTitle(net.kyori.adventure.title.Title.title(
                Component.text("KO!", TextColor.color(0xFF5555), TextDecoration.BOLD),
                Component.text("Kit: ", TextColor.color(0xAAAAAA))
                        .append(Component.text(kitName, TextColor.color(0xFFFF55), TextDecoration.BOLD)),
                net.kyori.adventure.title.Title.Times.times(
                        java.time.Duration.ofMillis(100),
                        java.time.Duration.ofMillis(1500),
                        java.time.Duration.ofMillis(500))
        ));
    }

    /**
     * Safety net: if a death event still somehow fires, suppress everything.
     */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent event) {
        Player dead = event.getEntity();
        if (!arenaListener.isInsideArena(dead.getUniqueId())) return;

        event.setKeepInventory(true);
        event.setKeepLevel(true);
        event.setDroppedExp(0);
        event.getDrops().clear();
        event.deathMessage(null);

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!dead.isOnline()) return;
            dead.spigot().respawn();

            double maxHealth = dead.getAttribute(Attribute.GENERIC_MAX_HEALTH).getValue();
            dead.setHealth(maxHealth);
            dead.setFoodLevel(20);
            dead.setSaturation(20f);
            dead.setFireTicks(0);
            dead.setFallDistance(0f);
            dead.getActivePotionEffects().forEach(pe -> dead.removePotionEffect(pe.getType()));
            plugin.getLootBeaconListener().clearFlameCharge(dead.getUniqueId());

            respawning.add(dead.getUniqueId());
            Location respawn = cfg.getRespawnPoint();
            if (respawn != null) dead.teleport(respawn);
            dead.setFallDistance(0f);
            respawning.remove(dead.getUniqueId());

            arenaListener.removePlayer(dead.getUniqueId());
            arenaListener.getInsidePlayers().add(dead.getUniqueId());
            kitManager.applyKit(dead);
            kitManager.updateStandNameForPlayer(dead, kitManager.getPlayerKit(dead.getUniqueId()));
        }, 1L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        if (arenaListener.isInsideArena(player.getUniqueId())) {
            arenaListener.leaveArena(player);
        }
    }

    public boolean isRespawning(java.util.UUID uuid) { return respawning.contains(uuid); }
}
