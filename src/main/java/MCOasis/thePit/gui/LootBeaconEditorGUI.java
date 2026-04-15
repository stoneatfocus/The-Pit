package MCOasis.thePit.gui;

import MCOasis.thePit.ThePit;
import MCOasis.thePit.managers.ConfigManager;
import MCOasis.thePit.models.LootBeacon;
import MCOasis.thePit.models.LootBeacon.LootEntry;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.List;

import static MCOasis.thePit.commands.PitCommand.*;
import static MCOasis.thePit.gui.AdminGUI.*;

/**
 * Editor for a single Loot Beacon's loot table, cooldown, and chances.
 *
 * Layout (6 rows = 54 slots):
 *   Row 0: border + beacon info at [4]
 *   Row 1: preset loot items (slots 9-17) — left-click to add with default chance
 *   Rows 2-3: current loot entries (slots 18-35) — left-click +5%, shift+left -5%, right-click remove
 *   Row 4: [36] cooldown -5  [37] cooldown display  [38] cooldown +5
 *   Row 5: [45] Back  [53] Save
 *
 * The player's own inventory is accessible below (slots 54+).
 * Left-clicking any item from their inventory adds it to the loot table with its quantity.
 */
public class LootBeaconEditorGUI implements Listener {

    private final ThePit plugin;
    private final Player player;
    private final ConfigManager cfg;
    private final int beaconIndex;
    private Inventory inventory;

    // Preset loot entries shown in row 1
    private static final LootEntry[] PRESETS = {
            new LootEntry("golden_apple",           "Golden Apple",           Material.GOLDEN_APPLE,           25),
            new LootEntry("enchanted_golden_apple", "Enchanted Golden Apple", Material.ENCHANTED_GOLDEN_APPLE,  3),
            new LootEntry("totem",                  "Totem of Undying",       Material.TOTEM_OF_UNDYING,        5),
            new LootEntry("cooked_beef",            "Steak x4",               Material.COOKED_BEEF,            20, 4),
            new LootEntry("dash_pearl",             "Dash Pearl",             Material.ENDER_PEARL,            15),
            new LootEntry("flame_charge",           "Flame Charge",           Material.FIRE_CHARGE,            15),
            new LootEntry("freeze_bomb",            "Freeze Bomb",            Material.SNOWBALL,               15),
            new LootEntry("surprise_egg",           "Surprise Egg",           Material.GHAST_SPAWN_EGG,        10),
            new LootEntry("wind_charge",            "Wind Charge",            Material.WIND_CHARGE,            20),
    };

    public LootBeaconEditorGUI(ThePit plugin, Player player, int beaconIndex) {
        this.plugin = plugin;
        this.player = player;
        this.cfg = plugin.getCfg();
        this.beaconIndex = beaconIndex;
    }

    public void open() {
        // Unregister any previous listener registration for this instance
        HandlerList.unregisterAll(this);

        List<LootBeacon> beacons = cfg.getLootBeacons();
        if (beaconIndex >= beacons.size()) {
            player.sendMessage(PREFIX.append(Component.text("Beacon not found.", RED)));
            return;
        }
        LootBeacon beacon = beacons.get(beaconIndex);

        inventory = Bukkit.createInventory(null, 54,
                Component.text("Beacon #" + (beaconIndex + 1) + " Loot",
                        TextColor.color(0x55FFAA), TextDecoration.BOLD));

        ItemStack pane = buildItem(Material.BLACK_STAINED_GLASS_PANE, " ");

        // Row 0: full border
        for (int i = 0; i < 9; i++) inventory.setItem(i, pane);
        // Row 4: all panes (cooldown buttons will override some)
        for (int i = 36; i < 45; i++) inventory.setItem(i, pane);
        // Row 5: full border + action buttons
        for (int i = 45; i < 54; i++) inventory.setItem(i, pane);

        // ── Row 0: info item ──────────────────────────────────────────────────
        inventory.setItem(4, buildItem(Material.BEACON,
                "§a§lBeacon #" + (beaconIndex + 1),
                "§7Cooldown: §e" + beacon.getCooldownSeconds() + "s",
                "§7Entries: §e" + beacon.getLootTable().size(),
                "",
                "§b▸ Row 2: §7click a preset to add it",
                "§a▸ Below: §7click any item from your inventory",
                "§7  to add it with its quantity",
                "",
                "§a▸ Left-click entry: §7+5% chance",
                "§6▸ Shift+Left entry: §7-5% chance",
                "§c▸ Right-click entry: §7remove"));

        // ── Row 1 (slots 9-17): Presets ───────────────────────────────────────
        for (int i = 0; i < PRESETS.length && i < 9; i++) {
            LootEntry p = PRESETS[i];
            String qtyTag = p.getQuantity() > 1 ? " §7(x" + p.getQuantity() + ")" : "";
            inventory.setItem(9 + i, buildItem(p.getMaterial(),
                    "§e§l" + p.getDisplayName(),
                    "§7Chance: §a" + String.format("%.0f%%", p.getChance()) + qtyTag,
                    "",
                    "§a▸ Click §7to add to beacon"));
        }

        // ── Rows 2-3 (slots 18-35): Current loot entries ─────────────────────
        List<LootEntry> table = beacon.getLootTable();
        for (int idx = 0; idx < table.size() && idx < 18; idx++) {
            LootEntry entry = table.get(idx);
            String qtyTag = entry.getQuantity() > 1 ? " §7(x" + entry.getQuantity() + ")" : "";
            inventory.setItem(18 + idx, buildItem(entry.getMaterial(),
                    "§e§l" + entry.getDisplayName(),
                    "§7Chance: §a" + String.format("%.1f%%", entry.getChance()) + qtyTag,
                    "§7ID: §f" + entry.getId(),
                    "",
                    "§a▸ Left-click: §7+5% chance",
                    "§6▸ Shift+Left: §7-5% chance",
                    "§c▸ Right-click: §7remove"));
        }

        if (table.isEmpty()) {
            inventory.setItem(26, buildItem(Material.BARRIER,
                    "§7No loot entries yet",
                    "§8Click a preset above or click any",
                    "§8item from your inventory below."));
        }

        // ── Row 4: Cooldown controls ──────────────────────────────────────────
        inventory.setItem(36, buildItem(Material.RED_STAINED_GLASS_PANE,  "§c-5s Cooldown"));
        inventory.setItem(37, buildItem(Material.CLOCK,
                "§e§lCooldown: " + beacon.getCooldownSeconds() + "s",
                "§7Adjust with the buttons on each side"));
        inventory.setItem(38, buildItem(Material.LIME_STAINED_GLASS_PANE, "§a+5s Cooldown"));

        // ── Row 5: Actions ────────────────────────────────────────────────────
        inventory.setItem(45, buildItem(Material.ARROW,    "§7<- Back to Beacon List"));
        inventory.setItem(53, buildItem(Material.LIME_DYE, "§a§lSave & Reload",
                "§7Save changes and reload beacons.",
                "§8Click to save"));

        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        player.openInventory(inventory);
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 1.2f);
    }

    // ── Event Handlers ────────────────────────────────────────────────────────

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (event.getInventory() != inventory) return;
        if (!(event.getWhoClicked() instanceof Player clicker) || !clicker.equals(player)) return;

        int raw = event.getRawSlot();

        List<LootBeacon> beacons = cfg.getLootBeacons();
        if (beaconIndex >= beacons.size()) { event.setCancelled(true); return; }
        LootBeacon beacon = beacons.get(beaconIndex);

        // ── Player inventory (raw >= 54): add item with quantity ──────────────
        if (raw >= 54) {
            ItemStack clicked = event.getCurrentItem();
            if (clicked == null || clicked.getType().isAir()) return;
            event.setCancelled(true);

            String matName = clicked.getType().name();
            String displayName = clicked.hasItemMeta() && clicked.getItemMeta().hasDisplayName()
                    ? net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
                            .plainText().serialize(clicked.getItemMeta().displayName())
                    : formatMaterialName(matName);
            String id = matName.toLowerCase();
            int qty = clicked.getAmount();

            beacon.getLootTable().add(new LootEntry(id, displayName, clicked.getType(), 10.0, qty));
            player.sendMessage(PREFIX
                    .append(Component.text("Added ", GREEN))
                    .append(Component.text(displayName + (qty > 1 ? " x" + qty : ""), YELLOW))
                    .append(Component.text(" (10% — adjust with clicks)", GRAY)));
            player.playSound(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.8f, 1.4f);
            player.closeInventory();
            Bukkit.getScheduler().runTaskLater(plugin, this::open, 1L);
            return;
        }

        // Everything in the top GUI is cancelled by default
        event.setCancelled(true);

        switch (raw) {
            case 45 -> { // Back
                player.closeInventory();
                Bukkit.getScheduler().runTaskLater(plugin,
                        () -> new LootBeaconListGUI(plugin, player).open(), 1L);
            }
            case 53 -> { // Save
                cfg.save();
                plugin.getLootBeaconManager().reload();
                player.sendMessage(PREFIX
                        .append(Component.text("Beacon saved & reloaded!", GREEN)));
                player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.2f);
                player.closeInventory();
                Bukkit.getScheduler().runTaskLater(plugin,
                        () -> new LootBeaconListGUI(plugin, player).open(), 1L);
            }
            case 36 -> { // Cooldown -
                beacon.setCooldownSeconds(Math.max(5, beacon.getCooldownSeconds() - 5));
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.5f, 1.0f);
                player.closeInventory();
                Bukkit.getScheduler().runTaskLater(plugin, this::open, 1L);
            }
            case 38 -> { // Cooldown +
                beacon.setCooldownSeconds(beacon.getCooldownSeconds() + 5);
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.5f, 1.4f);
                player.closeInventory();
                Bukkit.getScheduler().runTaskLater(plugin, this::open, 1L);
            }
            default -> {
                // Preset row (slots 9-17)
                if (raw >= 9 && raw <= 17) {
                    int idx = raw - 9;
                    if (idx >= PRESETS.length) return;
                    LootEntry p = PRESETS[idx];
                    beacon.getLootTable().add(
                            new LootEntry(p.getId(), p.getDisplayName(),
                                    p.getMaterial(), p.getChance(), p.getQuantity()));
                    player.sendMessage(PREFIX
                            .append(Component.text("Added preset ", GREEN))
                            .append(Component.text(p.getDisplayName(), YELLOW)));
                    player.playSound(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.8f, 1.4f);
                    player.closeInventory();
                    Bukkit.getScheduler().runTaskLater(plugin, this::open, 1L);
                }
                // Current entry slots (18-35)
                else if (raw >= 18 && raw <= 35) {
                    int idx = raw - 18;
                    List<LootEntry> table = beacon.getLootTable();
                    if (idx >= table.size()) return;
                    LootEntry entry = table.get(idx);

                    if (event.isRightClick()) {
                        table.remove(idx);
                        player.sendMessage(PREFIX
                                .append(Component.text("Removed ", RED))
                                .append(Component.text(entry.getDisplayName(), YELLOW)));
                        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.8f);
                    } else {
                        double delta = event.isShiftClick() ? -5.0 : 5.0;
                        entry.setChance(Math.max(1, Math.min(100, entry.getChance() + delta)));
                        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL,
                                0.5f, delta > 0 ? 1.4f : 0.8f);
                    }
                    player.closeInventory();
                    Bukkit.getScheduler().runTaskLater(plugin, this::open, 1L);
                }
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory() != inventory) return;
        if (!(event.getWhoClicked() instanceof Player clicker) || !clicker.equals(player)) return;
        for (int slot : event.getRawSlots()) {
            if (slot < 54) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getInventory() != inventory) return;
        HandlerList.unregisterAll(this);
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private static String formatMaterialName(String matName) {
        String[] words = matName.toLowerCase().split("_");
        StringBuilder sb = new StringBuilder();
        for (String w : words) {
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return sb.toString();
    }
}

