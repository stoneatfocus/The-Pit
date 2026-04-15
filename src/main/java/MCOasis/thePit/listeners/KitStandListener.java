package MCOasis.thePit.listeners;

import MCOasis.thePit.ThePit;
import MCOasis.thePit.managers.KitManager;
import MCOasis.thePit.managers.MessageManager;
import MCOasis.thePit.models.PitKit;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;

import static MCOasis.thePit.commands.PitCommand.*;

/**
 * Handles right-click on shared kit-selector armor stands.
 * Cycles the clicking player's kit and updates the stand display.
 */
public class KitStandListener implements Listener {

    private final ThePit plugin;
    private final KitManager kitManager;

    public KitStandListener(ThePit plugin) {
        this.plugin = plugin;
        this.kitManager = plugin.getKitManager();
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteractArmorStand(PlayerInteractAtEntityEvent event) {
        if (!(event.getRightClicked() instanceof ArmorStand stand)) return;
        if (!kitManager.isKitStand(stand)) return;

        event.setCancelled(true);
        Player player = event.getPlayer();

        // Cycle this player's selected kit
        String newKitId = kitManager.cycleKit(player.getUniqueId());
        if (newKitId == null) {
            player.sendMessage(PREFIX.append(Component.text("No kits available.", RED)));
            return;
        }

        PitKit kit = plugin.getCfg().getKit(newKitId);
        String displayName = kit != null ? kit.getDisplayName() : newKitId;

        // Update stand equipment AND name tag for this player
        kitManager.applyKitToStand(stand, kit);
        kitManager.updateStandNameForPlayer(player, newKitId);

        // If the player is inside the arena, hot-swap their kit immediately
        if (plugin.getArenaListener().isInsideArena(player.getUniqueId())) {
            kitManager.applyKit(player);
        }

        MessageManager msg = plugin.getMessages();
        player.sendMessage(Component.empty());
        msg.send(player, "kit.select-message", "kit", displayName);
        player.sendMessage(Component.empty());
        msg.playSound(player, "kit.select-sound-1");
        msg.playSoundDelayed(player, "kit.select-sound-2", 2L);
        msg.playSoundDelayed(player, "kit.select-sound-3", 4L);
    }
}
