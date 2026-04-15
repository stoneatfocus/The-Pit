package MCOasis.thePit.gui;

import MCOasis.thePit.ThePit;
import MCOasis.thePit.managers.ConfigManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

import static MCOasis.thePit.commands.PitCommand.*;
import static MCOasis.thePit.gui.AdminGUI.*;

/**
 * GUI that lists all configured no-fall-damage blocks.
 * Click one to remove it, or click "Clear All" to remove them all.
 *
 * Layout (6 rows = 54):
 *   Row 0: border
 *   Rows 1-3: no-fall block slots (up to 27)
 *   Row 4: border
 *   Row 5: [45] ← Back  [49] Clear All
 */
public class NoFallBlocksGUI implements Listener {

    private final ThePit plugin;
    private final Player player;
    private final ConfigManager cfg;
    private Inventory inventory;
    private final List<Location> blockList = new ArrayList<>();

    public NoFallBlocksGUI(ThePit plugin, Player player) {
        this.plugin = plugin;
        this.player = player;
        this.cfg = plugin.getCfg();
    }

    public void open() {
        inventory = Bukkit.createInventory(null, 54,
                Component.text("⚔ No-Fall Blocks", TextColor.color(0xAA55FF), TextDecoration.BOLD));

        // Border
        ItemStack pane = buildItem(Material.BLACK_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 9; i++) inventory.setItem(i, pane);
        for (int i = 36; i < 45; i++) inventory.setItem(i, pane);
        for (int i = 45; i < 54; i++) inventory.setItem(i, pane);

        // Populate no-fall blocks
        blockList.clear();
        blockList.addAll(cfg.getNoFallBlocks());

        int slot = 9;
        for (int idx = 0; idx < blockList.size() && slot <= 35; idx++) {
            Location loc = blockList.get(idx);
            String posStr = String.format("(%d, %d, %d)", loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
            String worldStr = loc.getWorld() != null ? loc.getWorld().getName() : "unknown";

            inventory.setItem(slot, buildItem(Material.FEATHER,
                    "§d" + posStr,
                    "§7World: §f" + worldStr,
                    "",
                    "§c▸ Click to remove"));
            slot++;
        }

        if (blockList.isEmpty()) {
            inventory.setItem(22, buildItem(Material.BARRIER, "§7No no-fall blocks",
                    "§8Use the No-Fall Tool to add some."));
        }

        // Back
        inventory.setItem(45, buildItem(Material.ARROW, "§7← Back to Admin"));

        // Clear All
        if (!blockList.isEmpty()) {
            inventory.setItem(49, buildItem(Material.TNT, "§c§lClear All",
                    "§7Remove all " + blockList.size() + " no-fall block(s).",
                    "§8Click to clear"));
        }

        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        player.openInventory(inventory);
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 1.2f);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (event.getInventory() != inventory) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player clicker) || !clicker.equals(player)) return;

        int slot = event.getRawSlot();

        if (slot == 45) {
            player.closeInventory();
            Bukkit.getScheduler().runTaskLater(plugin, () -> new AdminGUI(plugin, player).open(), 1L);
            return;
        }

        if (slot == 49 && !blockList.isEmpty()) {
            cfg.getNoFallBlocks().clear();
            cfg.save();
            player.sendMessage(PREFIX.append(Component.text("All no-fall blocks cleared!", RED)));
            player.playSound(player.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 0.5f, 1.2f);
            player.closeInventory();
            Bukkit.getScheduler().runTaskLater(plugin, () -> new NoFallBlocksGUI(plugin, player).open(), 1L);
            return;
        }

        // No-fall block removal (slots 9-35)
        if (slot >= 9 && slot <= 35) {
            int index = slot - 9;
            if (index >= blockList.size()) return;
            Location target = blockList.get(index);
            cfg.getNoFallBlocks().removeIf(l -> l.toBlockLocation().equals(target.toBlockLocation()));
            cfg.save();

            String posStr = String.format("(%d, %d, %d)", target.getBlockX(), target.getBlockY(), target.getBlockZ());
            player.sendMessage(PREFIX
                    .append(Component.text("No-fall block removed at ", RED))
                    .append(Component.text(posStr, AQUA)));
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 1.0f);
            player.closeInventory();
            Bukkit.getScheduler().runTaskLater(plugin, () -> new NoFallBlocksGUI(plugin, player).open(), 1L);
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getInventory() != inventory) return;
        HandlerList.unregisterAll(this);
    }
}

