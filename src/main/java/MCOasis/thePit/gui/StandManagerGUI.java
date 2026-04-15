package MCOasis.thePit.gui;

import MCOasis.thePit.ThePit;
import MCOasis.thePit.commands.PitCommand;
import MCOasis.thePit.managers.ConfigManager;
import MCOasis.thePit.managers.KitManager;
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
 * GUI to manage shared kit-selector armor stand locations.
 * Click a stand to remove it, or click "Spawn Here" to add one at the admin's position.
 *
 * Layout (6 rows = 54):
 *   Row 0: border
 *   Rows 1-3: stand location slots (up to 27)
 *   Row 4: border
 *   Row 5: [45] ← Back  [49] + Spawn Here  [53] Remove All
 */
public class StandManagerGUI implements Listener {

    private final ThePit plugin;
    private final Player player;
    private final ConfigManager cfg;
    private final KitManager kitManager;
    private Inventory inventory;
    private final List<Location> standList = new ArrayList<>();

    public StandManagerGUI(ThePit plugin, Player player) {
        this.plugin = plugin;
        this.player = player;
        this.cfg = plugin.getCfg();
        this.kitManager = plugin.getKitManager();
    }

    public void open() {
        inventory = Bukkit.createInventory(null, 54,
                Component.text("⚔ Armor Stands", TextColor.color(0xFFAA00), TextDecoration.BOLD));

        // Border
        ItemStack pane = buildItem(Material.BLACK_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 9; i++) inventory.setItem(i, pane);
        for (int i = 36; i < 45; i++) inventory.setItem(i, pane);
        for (int i = 45; i < 54; i++) inventory.setItem(i, pane);

        // Populate stand locations
        standList.clear();
        standList.addAll(cfg.getStandLocations());

        int slot = 9;
        for (int idx = 0; idx < standList.size() && slot <= 35; idx++) {
            Location loc = standList.get(idx);
            String posStr = String.format("(%.1f, %.1f, %.1f)", loc.getX(), loc.getY(), loc.getZ());
            String worldStr = loc.getWorld() != null ? loc.getWorld().getName() : "unknown";

            inventory.setItem(slot, buildItem(Material.ARMOR_STAND,
                    "§6Stand #" + (idx + 1),
                    "§7Pos: §f" + posStr,
                    "§7World: §f" + worldStr,
                    "",
                    "§c▸ Click to remove"));
            slot++;
        }

        if (standList.isEmpty()) {
            inventory.setItem(22, buildItem(Material.BARRIER, "§7No armor stands",
                    "§8Click '+ Spawn Here' to add one."));
        }

        // Back
        inventory.setItem(45, buildItem(Material.ARROW, "§7← Back to Admin"));

        // Spawn here
        inventory.setItem(49, buildItem(Material.EMERALD, "§a§l+ Spawn Here",
                "§7Spawn a shared kit-selector stand",
                "§7at your current position.",
                "§8Click to spawn"));

        // Remove all
        if (!standList.isEmpty()) {
            inventory.setItem(53, buildItem(Material.TNT, "§c§lRemove All",
                    "§7Remove all " + standList.size() + " stand(s).",
                    "§8Click to remove"));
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

        if (slot == 49) {
            // Spawn stand at player location
            Location loc = player.getLocation();
            cfg.getStandLocations().add(loc);
            cfg.save();
            kitManager.spawnStandAt(loc);

            player.sendMessage(PREFIX
                    .append(Component.text("Armor stand spawned ", GREEN))
                    .append(Component.text("at ", GRAY))
                    .append(PitCommand.formatLoc(loc)));
            player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_PLACE, 0.5f, 1.2f);
            player.closeInventory();
            Bukkit.getScheduler().runTaskLater(plugin, () -> new StandManagerGUI(plugin, player).open(), 1L);
            return;
        }

        if (slot == 53 && !standList.isEmpty()) {
            // Remove all
            cfg.getStandLocations().clear();
            cfg.save();
            kitManager.removeAllStands();
            player.sendMessage(PREFIX.append(Component.text("All armor stands removed!", RED)));
            player.playSound(player.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 0.5f, 1.2f);
            player.closeInventory();
            Bukkit.getScheduler().runTaskLater(plugin, () -> new StandManagerGUI(plugin, player).open(), 1L);
            return;
        }

        // Stand removal (slots 9-35)
        if (slot >= 9 && slot <= 35) {
            int index = slot - 9;
            if (index >= standList.size()) return;
            Location target = standList.get(index);

            // Remove from config
            cfg.getStandLocations().remove(index);
            cfg.save();

            // Remove the entity near that location
            kitManager.removeStandNear(target);

            String posStr = String.format("(%.1f, %.1f, %.1f)", target.getX(), target.getY(), target.getZ());
            player.sendMessage(PREFIX
                    .append(Component.text("Stand removed at ", RED))
                    .append(Component.text(posStr, AQUA)));
            player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_BREAK, 0.5f, 1.2f);
            player.closeInventory();
            Bukkit.getScheduler().runTaskLater(plugin, () -> new StandManagerGUI(plugin, player).open(), 1L);
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getInventory() != inventory) return;
        HandlerList.unregisterAll(this);
    }
}
