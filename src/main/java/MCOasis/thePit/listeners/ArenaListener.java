package MCOasis.thePit.listeners;

import MCOasis.thePit.ThePit;
import MCOasis.thePit.managers.ConfigManager;
import MCOasis.thePit.managers.KitManager;
import MCOasis.thePit.managers.MessageManager;
import MCOasis.thePit.models.PitKit;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerMoveEvent;

import java.util.*;

import static MCOasis.thePit.commands.PitCommand.*;

public class ArenaListener implements Listener {

    private final ThePit plugin;
    private final ConfigManager cfg;
    private final KitManager kitManager;

    private final Set<UUID> insidePlayers = new HashSet<>();
    private DeathListener deathListener;

    public ArenaListener(ThePit plugin) {
        this.plugin = plugin;
        this.cfg = plugin.getCfg();
        this.kitManager = plugin.getKitManager();
    }

    /** Set after DeathListener is constructed — breaks circular dependency. */
    public void setDeathListener(DeathListener dl) { this.deathListener = dl; }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        if (!isCorrectWorld(player)) return;

        // Suppress all arena-boundary logic during a death-respawn teleport
        if (deathListener != null && deathListener.isRespawning(player.getUniqueId())) return;

        Location from = event.getFrom();
        Location to   = event.getTo();
        if (to == null) return;

        boolean wasInside = insidePlayers.contains(player.getUniqueId());
        boolean isInside  = cfg.isInsideArena(to);

        if (!wasInside && isInside) {
            // Admin in edit mode: track presence but skip kit
            if (cfg.isEditMode(player.getUniqueId())) {
                insidePlayers.add(player.getUniqueId());
                return;
            }
            enterArena(player);
            return;
        }
        if (wasInside && !isInside) {
            leaveArena(player);
            return;
        }

        // Entry block check (only when not already inside and block changed)
        if (!wasInside
                && (from.getBlockX() != to.getBlockX()
                    || from.getBlockY() != to.getBlockY()
                    || from.getBlockZ() != to.getBlockZ())
                && cfg.isEntryBlock(to)) {
            // Admin in edit mode: skip kit activation
            if (cfg.isEditMode(player.getUniqueId())) return;
            enterArena(player);
        }
    }

    /**
     * Fall damage rules:
     *  - Landing on a designated no-fall block → always cancelled.
     *  - Inside the arena but NOT on a no-fall block → always allowed
     */
    @EventHandler(priority = EventPriority.HIGH)
    public void onFallDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL) return;
        if (!isCorrectWorld(player)) return;

        // When the damage event fires the player's Y can be anywhere from
        // groundY+0.0 to groundY+0.6 depending on timing.  Check the block
        // at feet-level AND one below so we never miss the landing surface.
        boolean isNoFall = isLandingOnNoFallBlock(player);

        if (isNoFall) {
            event.setCancelled(true);
        } else if (insidePlayers.contains(player.getUniqueId())) {
            // Ensure fall damage is never silently swallowed inside the arena
            event.setCancelled(false);
        }
    }

    /**
     * Returns true if any of the blocks immediately at or below the player's
     * feet is a registered no-fall block.
     */
    private boolean isLandingOnNoFallBlock(Player player) {
        int baseY = player.getLocation().getBlockY();
        for (int dy = 0; dy >= -2; dy--) {
            Location check = new Location(
                    player.getWorld(),
                    player.getLocation().getBlockX(),
                    baseY + dy,
                    player.getLocation().getBlockZ()
            );
            if (cfg.isNoFallBlock(check)) return true;
        }
        return false;
    }

    public void enterArena(Player player) {
        if (insidePlayers.contains(player.getUniqueId())) return;
        insidePlayers.add(player.getUniqueId());

        plugin.getArenaSession().snapshotInventory(player);
        kitManager.applyKit(player);

        String kitId = kitManager.getPlayerKit(player.getUniqueId());
        String kitName = Optional.ofNullable(cfg.getKit(kitId))
                .map(PitKit::getDisplayName).orElse("None");

        // Update stand name for this player via packets
        kitManager.updateStandNameForPlayer(player, kitId);

        MessageManager msg = plugin.getMessages();
        player.sendMessage(Component.empty());
        msg.send(player, "arena.enter-message", "kit", kitName);
        player.sendMessage(Component.empty());
        msg.playSound(player, "arena.enter-sound");
    }

    public void leaveArena(Player player) {
        if (!insidePlayers.remove(player.getUniqueId())) return;

        // Clear any active flame charge particles
        plugin.getLootBeaconListener().clearFlameCharge(player.getUniqueId());

        // Only restore inventory if this player actually had a kit applied
        // (edit-mode admins never got a snapshot, so skip restore for them)
        if (plugin.getArenaSession().hasSnapshot(player.getUniqueId())) {
            // Wipe kit items before restoring — prevents keeping arena loot
            player.getInventory().clear();
            player.getActivePotionEffects().forEach(pe -> player.removePotionEffect(pe.getType()));
            player.setFireTicks(0);
            player.setFallDistance(0f);
            plugin.getArenaSession().restoreInventory(player);
        }

        // Reset stand name to generic for this player
        kitManager.resetStandNameForPlayer(player);

        MessageManager msg = plugin.getMessages();
        msg.send(player, "arena.leave-message");
        msg.playSound(player, "arena.leave-sound");
    }

    public boolean isInsideArena(UUID uuid) { return insidePlayers.contains(uuid); }
    public void removePlayer(UUID uuid)     { insidePlayers.remove(uuid); }
    public Set<UUID> getInsidePlayers()     { return insidePlayers; }

    private boolean isCorrectWorld(Player player) {
        return player.getWorld().getName().equals(cfg.getPitWorldName());
    }
}
