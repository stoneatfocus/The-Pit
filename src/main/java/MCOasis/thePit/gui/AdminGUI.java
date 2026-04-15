package MCOasis.thePit.gui;

import MCOasis.thePit.ThePit;
import MCOasis.thePit.commands.PitCommand;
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
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;

import static MCOasis.thePit.commands.PitCommand.*;

/**
 * Main admin GUI opened by right-clicking the admin Nether Star.
 * Layout (6 rows = 54 slots):
 *
 *   Row 0: border
 *   Row 1: [10] Pos1  [11] Pos2  [13] Respawn  [15] Setup Tool  [16] No-Fall Tool
 *   Row 2: border
 *   Row 3: [28] Kit Manager  [30] Entry Blocks  [32] No-Fall Blocks  [34] Armor Stands
 *   Row 4: border
 *   Row 5: [49] Reload Config
 */
public class AdminGUI implements Listener {

    private static final String TITLE = "⚔ ThePit Admin";

    private final ThePit plugin;
    private final Player player;
    private final ConfigManager cfg;
    private Inventory inventory;

    public AdminGUI(ThePit plugin, Player player) {
        this.plugin = plugin;
        this.player = player;
        this.cfg = plugin.getCfg();
    }

    public void open() {
        inventory = Bukkit.createInventory(null, 54,
                Component.text(TITLE, TextColor.color(0xFFAA00), TextDecoration.BOLD));

        fillBorder();

        boolean editMode = plugin.getCfg().isEditMode(player.getUniqueId());

        // ── Row 1: Setup actions ──────────────────────────────────────────
        // Pos1
        Location min = cfg.getArenaMin();
        inventory.setItem(10, buildItem(Material.RED_CONCRETE, "&cPos 1",
                min != null ? locString(min) : "§7Not set",
                "§8Click to set to your position"));

        // Pos2
        Location max = cfg.getArenaMax();
        inventory.setItem(11, buildItem(Material.BLUE_CONCRETE, "&9Pos 2",
                max != null ? locString(max) : "§7Not set",
                "§8Click to set to your position"));

        // Respawn
        Location resp = cfg.getRespawnPoint();
        inventory.setItem(13, buildItem(Material.RESPAWN_ANCHOR, "&dRespawn Point",
                resp != null ? locString(resp) : "§7Not set",
                "§8Click to set to your position"));

        // Edit Mode toggle
        inventory.setItem(12, buildItem(
                editMode ? Material.LIME_CONCRETE : Material.RED_CONCRETE,
                editMode ? "&a&lEdit Mode: ON" : "&c&lEdit Mode: OFF",
                editMode ? "§7You won't trigger kit activation" : "§7You trigger kits normally",
                editMode ? "§7while inside the arena." : "§7(normal player behaviour)",
                "",
                "§8Click to toggle"));

        // Entry Block Setup Tool
        inventory.setItem(15, buildItem(Material.BLAZE_ROD, "&6Entry Block Tool",
                "§7Right-click blocks to add entry triggers",
                "§7Left-click to remove them",
                "§8Click to receive the tool"));

        // No-Fall Block Tool
        inventory.setItem(16, buildItem(Material.BREEZE_ROD, "&5No-Fall Block Tool",
                "§7Right-click blocks to add no-fall zones",
                "§7Left-click to remove them",
                "§8Click to receive the tool"));

        // ── Row 3: Management sections ────────────────────────────────────
        int kitCount = cfg.getKits().size();
        inventory.setItem(28, buildItem(Material.DIAMOND_SWORD, "&b⚔ Kit Manager",
                "§7" + kitCount + " kit(s) configured",
                "§8Click to manage kits"));

        int entryCount = cfg.getEntryBlocks().size();
        inventory.setItem(29, buildItem(Material.IRON_BARS, "&eEntry Blocks",
                "§7" + entryCount + " entry block(s)",
                "§8Click to view & remove"));

        int noFallCount = cfg.getNoFallBlocks().size();
        inventory.setItem(30, buildItem(Material.FEATHER, "&5No-Fall Blocks",
                "§7" + noFallCount + " no-fall block(s)",
                "§8Click to view & remove"));

        int standCount = cfg.getStandLocations().size();
        inventory.setItem(32, buildItem(Material.ARMOR_STAND, "&6Armor Stands",
                "§7" + standCount + " stand location(s)",
                "§8Click to manage stands"));

        int beaconCount = cfg.getLootBeacons().size();
        inventory.setItem(34, buildItem(Material.BEACON, "&a✦ Loot Beacons",
                "§7" + beaconCount + " beacon(s) configured",
                "§7Spawns items above blocks with",
                "§7configurable loot & cooldowns",
                "§8Click to manage beacons"));

        // ── Row 5: Reload + Give Items ────────────────────────────────────────
        inventory.setItem(49, buildItem(Material.COMMAND_BLOCK, "&aReload Config",
                "§7Reload config.yml, stats.yml",
                "§7and messages.yml",
                "§8Click to reload"));

        inventory.setItem(47, buildItem(Material.FIRE_CHARGE, "&6✦ Give Custom Items",
                "§7Gives you one of each custom",
                "§7loot item for testing:",
                "§8  Dash Pearl, Flame Charge,",
                "§8  Freeze Bomb, Surprise Egg",
                "",
                "§8Click to receive all items"));

        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        player.openInventory(inventory);
        player.playSound(player.getLocation(), Sound.BLOCK_CHEST_OPEN, 0.5f, 1.2f);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (event.getInventory() != inventory) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player clicker)) return;
        if (!clicker.equals(player)) return;

        switch (event.getRawSlot()) {
            case 10 -> { // Pos1
                Location loc = player.getLocation().toBlockLocation();
                cfg.setArenaMin(loc);
                cfg.setPitWorldName(loc.getWorld().getName());
                cfg.save();
                player.sendMessage(PREFIX.append(Component.text("Pos 1 ", AQUA, TextDecoration.BOLD))
                        .append(Component.text("set to ", GREEN))
                        .append(PitCommand.formatLoc(loc)));
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1.0f);
                player.closeInventory();
                Bukkit.getScheduler().runTaskLater(plugin, () -> new AdminGUI(plugin, player).open(), 1L);
            }
            case 11 -> { // Pos2
                Location loc = player.getLocation().toBlockLocation();
                cfg.setArenaMax(loc);
                cfg.setPitWorldName(loc.getWorld().getName());
                cfg.save();
                player.sendMessage(PREFIX.append(Component.text("Pos 2 ", AQUA, TextDecoration.BOLD))
                        .append(Component.text("set to ", GREEN))
                        .append(PitCommand.formatLoc(loc)));
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1.4f);
                player.closeInventory();
                Bukkit.getScheduler().runTaskLater(plugin, () -> new AdminGUI(plugin, player).open(), 1L);
            }
            case 12 -> { // Edit Mode toggle
                boolean current = cfg.isEditMode(player.getUniqueId());
                cfg.setEditMode(player.getUniqueId(), !current);
                boolean now = !current;
                player.sendMessage(PREFIX
                        .append(Component.text("Edit Mode ", now ? GREEN : RED, TextDecoration.BOLD))
                        .append(Component.text(now ? "ON" : "OFF", now ? GREEN : RED, TextDecoration.BOLD))
                        .append(Component.text(" — kit activation " + (now ? "disabled" : "enabled") + " for you.", GRAY)));
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, now ? 1.6f : 0.8f);
                player.closeInventory();
                Bukkit.getScheduler().runTaskLater(plugin, () -> new AdminGUI(plugin, player).open(), 1L);
            }
            case 13 -> { // Respawn
                Location loc = player.getLocation();
                cfg.setRespawnPoint(loc);
                cfg.save();
                player.sendMessage(PREFIX.append(Component.text("Respawn ", GREEN, TextDecoration.BOLD))
                        .append(Component.text("set to ", GRAY))
                        .append(PitCommand.formatLoc(loc)));
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 1f, 1.2f);
                player.closeInventory();
                Bukkit.getScheduler().runTaskLater(plugin, () -> new AdminGUI(plugin, player).open(), 1L);
            }
            case 15 -> { // Entry Block Setup Tool
                player.closeInventory();
                PitCommand.giveSetupTool(player);
            }
            case 16 -> { // No-Fall Block Tool
                player.closeInventory();
                PitCommand.giveNoFallTool(player);
            }
            case 28 -> { // Kit Manager
                player.closeInventory();
                Bukkit.getScheduler().runTaskLater(plugin, () -> new KitListGUI(plugin, player).open(), 1L);
            }
            case 29 -> { // Entry Blocks
                player.closeInventory();
                Bukkit.getScheduler().runTaskLater(plugin, () -> new EntryBlocksGUI(plugin, player).open(), 1L);
            }
            case 30 -> { // No-Fall Blocks
                player.closeInventory();
                Bukkit.getScheduler().runTaskLater(plugin, () -> new NoFallBlocksGUI(plugin, player).open(), 1L);
            }
            case 32 -> { // Armor Stands
                player.closeInventory();
                Bukkit.getScheduler().runTaskLater(plugin, () -> new StandManagerGUI(plugin, player).open(), 1L);
            }
            case 34 -> { // Loot Beacons
                player.closeInventory();
                Bukkit.getScheduler().runTaskLater(plugin, () -> new LootBeaconListGUI(plugin, player).open(), 1L);
            }
            case 49 -> { // Reload
                cfg.load();
                plugin.getStats().load();
                plugin.getMessages().load();
                plugin.getLootBeaconManager().reload();
                player.sendMessage(PREFIX.append(Component.text("Configuration reloaded!", GREEN)));
                player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.2f);
                player.closeInventory();
                Bukkit.getScheduler().runTaskLater(plugin, () -> new AdminGUI(plugin, player).open(), 1L);
            }
            case 47 -> { // Give Custom Items
                player.closeInventory();
                PitCommand.giveCustomItems(player);
            }
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getInventory() != inventory) return;
        HandlerList.unregisterAll(this);
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private void fillBorder() {
        ItemStack pane = buildItem(Material.BLACK_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 9; i++) inventory.setItem(i, pane);
        for (int i = 18; i < 27; i++) inventory.setItem(i, pane);
        for (int i = 36; i < 45; i++) inventory.setItem(i, pane);
        for (int i = 45; i < 54; i++) inventory.setItem(i, pane);
        // Side borders rows 1 & 3
        for (int row : new int[]{1, 3}) {
            inventory.setItem(row * 9, pane);
            inventory.setItem(row * 9 + 8, pane);
        }
    }

    public static ItemStack buildItem(Material mat, String name, String... lore) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(colorize(name).decoration(TextDecoration.ITALIC, false));
        if (lore.length > 0) {
            meta.lore(java.util.Arrays.stream(lore)
                    .map(l -> colorize(l).decoration(TextDecoration.ITALIC, false))
                    .collect(java.util.stream.Collectors.toList()));
        }
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
        item.setItemMeta(meta);
        return item;
    }

    /** Simple §-code / &-code colorizer → Adventure Component */
    public static Component colorize(String text) {
        String s = text.replace('&', '§');
        return Component.text("").append(net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
                .legacySection().deserialize(s));
    }

    static String locString(Location loc) {
        return String.format("§7(%d, %d, %d) §8%s",
                loc.getBlockX(), loc.getBlockY(), loc.getBlockZ(),
                loc.getWorld().getName());
    }
}
