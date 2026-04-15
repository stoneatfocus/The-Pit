package MCOasis.thePit.gui;

import MCOasis.thePit.ThePit;
import MCOasis.thePit.commands.PitCommand;
import MCOasis.thePit.managers.ConfigManager;
import MCOasis.thePit.models.LootBeacon;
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
 * GUI to manage Loot Beacon locations.
 * Click a beacon to edit its loot table, or spawn a new one.
 *
 * Layout (6 rows = 54):
 *   Row 0: border
 *   Rows 1-3: beacon slots (up to 27)
 *   Row 4: border
 *   Row 5: [45] ← Back  [49] + Add Here  [53] Remove All
 */
public class LootBeaconListGUI implements Listener {

    private final ThePit plugin;
    private final Player player;
    private final ConfigManager cfg;
    private Inventory inventory;
    private final List<LootBeacon> beaconList = new ArrayList<>();

    public LootBeaconListGUI(ThePit plugin, Player player) {
        this.plugin = plugin;
        this.player = player;
        this.cfg = plugin.getCfg();
    }

    public void open() {
        inventory = Bukkit.createInventory(null, 54,
                Component.text("⚔ Loot Beacons", TextColor.color(0x55FFAA), TextDecoration.BOLD));

        ItemStack pane = buildItem(Material.BLACK_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 9; i++) inventory.setItem(i, pane);
        for (int i = 36; i < 45; i++) inventory.setItem(i, pane);
        for (int i = 45; i < 54; i++) inventory.setItem(i, pane);

        beaconList.clear();
        beaconList.addAll(cfg.getLootBeacons());

        int slot = 9;
        for (int idx = 0; idx < beaconList.size() && slot <= 35; idx++) {
            LootBeacon beacon = beaconList.get(idx);
            Location loc = beacon.getLocation();
            String posStr = String.format("(%d, %d, %d)", loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
            String worldStr = loc.getWorld() != null ? loc.getWorld().getName() : "unknown";

            inventory.setItem(slot, buildItem(Material.BEACON,
                    "§a§lBeacon #" + (idx + 1),
                    "§7Pos: §f" + posStr,
                    "§7World: §f" + worldStr,
                    "§7Cooldown: §e" + beacon.getCooldownSeconds() + "s",
                    "§7Loot entries: §e" + beacon.getLootTable().size(),
                    "",
                    "§a▸ Left-click to edit loot table",
                    "§c▸ Right-click to remove"));
            slot++;
        }

        if (beaconList.isEmpty()) {
            inventory.setItem(22, buildItem(Material.BARRIER, "§7No loot beacons",
                    "§8Click '+ Add Here' to place one."));
        }

        inventory.setItem(45, buildItem(Material.ARROW, "§7← Back to Admin"));
        inventory.setItem(49, buildItem(Material.EMERALD, "§a§l+ Add Here",
                "§7Place a loot beacon at your",
                "§7current block position.",
                "§7Default cooldown: 30s",
                "§8Click to add"));
        if (!beaconList.isEmpty()) {
            inventory.setItem(53, buildItem(Material.TNT, "§c§lRemove All",
                    "§7Remove all " + beaconList.size() + " beacon(s).",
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
            Location loc = player.getLocation().toBlockLocation();
            LootBeacon beacon = new LootBeacon(loc, 30);
            // Add default loot entries (the 4 custom items + some vanilla)
            beacon.getLootTable().add(new LootBeacon.LootEntry("golden_apple", "Golden Apple", Material.GOLDEN_APPLE, 30));
            beacon.getLootTable().add(new LootBeacon.LootEntry("dash_pearl", "Dash Pearl", Material.ENDER_PEARL, 15));
            beacon.getLootTable().add(new LootBeacon.LootEntry("flame_charge", "Flame Charge", Material.FIRE_CHARGE, 15));
            beacon.getLootTable().add(new LootBeacon.LootEntry("freeze_bomb", "Freeze Bomb", Material.SNOWBALL, 15));
            beacon.getLootTable().add(new LootBeacon.LootEntry("surprise_egg", "Surprise Egg", Material.GHAST_SPAWN_EGG, 10));
            beacon.getLootTable().add(new LootBeacon.LootEntry("totem", "Totem of Undying", Material.TOTEM_OF_UNDYING, 5));
            beacon.getLootTable().add(new LootBeacon.LootEntry("strength_potion", "Strength Potion", Material.POTION, 10));
            cfg.getLootBeacons().add(beacon);
            cfg.save();
            plugin.getLootBeaconManager().reload();
            player.sendMessage(PREFIX.append(Component.text("Loot beacon added ", GREEN))
                    .append(Component.text("at ", GRAY)).append(PitCommand.formatLoc(loc)));
            player.playSound(player.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 0.6f, 1.2f);
            player.closeInventory();
            Bukkit.getScheduler().runTaskLater(plugin, () -> new LootBeaconListGUI(plugin, player).open(), 1L);
            return;
        }

        if (slot == 53 && !beaconList.isEmpty()) {
            cfg.getLootBeacons().clear();
            cfg.save();
            plugin.getLootBeaconManager().reload();
            player.sendMessage(PREFIX.append(Component.text("All loot beacons removed!", RED)));
            player.playSound(player.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 0.5f, 1.2f);
            player.closeInventory();
            Bukkit.getScheduler().runTaskLater(plugin, () -> new LootBeaconListGUI(plugin, player).open(), 1L);
            return;
        }

        if (slot >= 9 && slot <= 35) {
            int index = slot - 9;
            if (index >= beaconList.size()) return;

            if (event.isRightClick()) {
                cfg.getLootBeacons().remove(index);
                cfg.save();
                plugin.getLootBeaconManager().reload();
                player.sendMessage(PREFIX.append(Component.text("Beacon removed!", RED)));
                player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_BREAK, 0.5f, 1.2f);
                player.closeInventory();
                Bukkit.getScheduler().runTaskLater(plugin, () -> new LootBeaconListGUI(plugin, player).open(), 1L);
            } else {
                player.closeInventory();
                int fIndex = index;
                Bukkit.getScheduler().runTaskLater(plugin, () ->
                        new LootBeaconEditorGUI(plugin, player, fIndex).open(), 1L);
            }
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getInventory() != inventory) return;
        HandlerList.unregisterAll(this);
    }
}

