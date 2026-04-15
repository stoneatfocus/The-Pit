package MCOasis.thePit.listeners;

import MCOasis.thePit.ThePit;
import MCOasis.thePit.commands.PitCommand;
import MCOasis.thePit.gui.AdminGUI;
import MCOasis.thePit.managers.ConfigManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

import static MCOasis.thePit.commands.PitCommand.*;

/**
 * Handles right-click (add) and left-click (remove) with both:
 *  - Blaze Rod setup tool (entry blocks)
 *  - Breeze Rod no-fall tool (no-fall blocks)
 *  - Nether Star admin item (open admin GUI)
 */
public class SetupToolListener implements Listener {

    private final ThePit plugin;
    private final ConfigManager cfg;

    public SetupToolListener(ThePit plugin) {
        this.plugin = plugin;
        this.cfg = plugin.getCfg();
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Player player = event.getPlayer();

        // ── Admin Item (Nether Star) ──────────────────────────────────────
        if (PitCommand.isAdminItem(event.getItem())) {
            if (!player.hasPermission("thepit.admin")) return;
            if (event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK) {
                event.setCancelled(true);
                new AdminGUI(plugin, player).open();
            }
            return;
        }

        // ── Entry Block Tool (Blaze Rod) ──────────────────────────────────
        if (PitCommand.isSetupTool(event.getItem())) {
            if (!player.hasPermission("thepit.admin")) return;
            event.setCancelled(true);

            Block block = event.getClickedBlock();
            if (block == null) return;
            Location blockLoc = block.getLocation().toBlockLocation();

            if (event.getAction() == Action.RIGHT_CLICK_BLOCK) {
                if (cfg.getEntryBlocks().stream().anyMatch(l -> l.toBlockLocation().equals(blockLoc))) {
                    player.sendMessage(PREFIX
                            .append(Component.text("That block is already an entry trigger.", RED)));
                    player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.5f);
                    return;
                }
                cfg.getEntryBlocks().add(blockLoc);
                cfg.save();

                player.sendMessage(PREFIX
                        .append(Component.text("✓ Entry block added ", GREEN, TextDecoration.BOLD))
                        .append(Component.text("at ", GRAY))
                        .append(PitCommand.formatLoc(blockLoc)));
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1.4f);

            } else if (event.getAction() == Action.LEFT_CLICK_BLOCK) {
                boolean removed = cfg.getEntryBlocks().removeIf(l -> l.toBlockLocation().equals(blockLoc));
                if (removed) {
                    cfg.save();
                    player.sendMessage(PREFIX
                            .append(Component.text("✗ Entry block removed ", RED, TextDecoration.BOLD))
                            .append(Component.text("at ", GRAY))
                            .append(PitCommand.formatLoc(blockLoc)));
                    player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 1.0f);
                } else {
                    player.sendMessage(PREFIX
                            .append(Component.text("No entry block at that position.", GRAY)));
                    player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.5f);
                }
            }
            return;
        }

        // ── No-Fall Block Tool (Breeze Rod) ───────────────────────────────
        if (PitCommand.isNoFallTool(event.getItem())) {
            if (!player.hasPermission("thepit.admin")) return;
            event.setCancelled(true);

            Block block = event.getClickedBlock();
            if (block == null) return;
            Location blockLoc = block.getLocation().toBlockLocation();

            if (event.getAction() == Action.RIGHT_CLICK_BLOCK) {
                if (cfg.getNoFallBlocks().stream().anyMatch(l -> l.toBlockLocation().equals(blockLoc))) {
                    player.sendMessage(PREFIX
                            .append(Component.text("That block is already a no-fall block.", RED)));
                    player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.5f);
                    return;
                }
                cfg.getNoFallBlocks().add(blockLoc);
                cfg.save();

                player.sendMessage(PREFIX
                        .append(Component.text("✓ No-fall block added ", TextColor.color(0xAA55FF), TextDecoration.BOLD))
                        .append(Component.text("at ", GRAY))
                        .append(PitCommand.formatLoc(blockLoc)));
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1.6f);

            } else if (event.getAction() == Action.LEFT_CLICK_BLOCK) {
                boolean removed = cfg.getNoFallBlocks().removeIf(l -> l.toBlockLocation().equals(blockLoc));
                if (removed) {
                    cfg.save();
                    player.sendMessage(PREFIX
                            .append(Component.text("✗ No-fall block removed ", RED, TextDecoration.BOLD))
                            .append(Component.text("at ", GRAY))
                            .append(PitCommand.formatLoc(blockLoc)));
                    player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 1.0f);
                } else {
                    player.sendMessage(PREFIX
                            .append(Component.text("No no-fall block at that position.", GRAY)));
                    player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.5f);
                }
            }
        }
    }
}
