package MCOasis.thePit.gui;

import MCOasis.thePit.ThePit;
import MCOasis.thePit.managers.ConfigManager;
import MCOasis.thePit.models.PitKit;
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
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static MCOasis.thePit.commands.PitCommand.*;
import static MCOasis.thePit.gui.AdminGUI.*;

/**
 * Kit Editor GUI — create a new kit or edit an existing one.
 *
 * When creating: captures admin's full inventory for the kit.
 * When editing: shows the kit's items in editable slots – drag items in/out.
 *
 * Layout (6 rows = 54):
 *   Row 0: border + kit name display at [4]
 *   Row 1: [9-17]   Kit hotbar items (slots 0-8) — EDITABLE (drag items in)
 *   Row 2: [18] Helmet [19] Chest [20] Legs [21] Boots [22] border [23] Offhand
 *   Row 3: border
 *   Row 4: border
 *   Row 5: [45] ← Back  [49] ⬇ Capture Inventory  [53] ✓ Save
 *
 * Stand display is auto-synced: mainhand=slot 0, offhand=slot 23,
 * armor = helmet/chest/legs/boots from the kit.
 */
public class KitEditorGUI implements Listener {

    private final ThePit plugin;
    private final Player player;
    private final ConfigManager cfg;
    private PitKit kit;
    private final boolean creating;
    private Inventory inventory;

    // Editable slot indices
    private static final int[] HOTBAR_SLOTS = {9, 10, 11, 12, 13, 14, 15, 16, 17};
    private static final int HELMET_SLOT = 18;
    private static final int CHEST_SLOT = 19;
    private static final int LEGS_SLOT = 20;
    private static final int BOOTS_SLOT = 21;
    private static final int OFFHAND_SLOT = 23;

    private static final Set<Integer> EDITABLE_SLOTS = Set.of(
            9, 10, 11, 12, 13, 14, 15, 16, 17,  // hotbar
            18, 19, 20, 21,                        // armor
            23                                     // offhand
    );

    private boolean awaitingName = false;

    /**
     * @param existingKit null to create a new kit, non-null to edit
     */
    public KitEditorGUI(ThePit plugin, Player player, PitKit existingKit) {
        this.plugin = plugin;
        this.player = player;
        this.cfg = plugin.getCfg();
        this.creating = (existingKit == null);

        if (creating) {
            this.kit = captureFullKit(player, "newkit");
        } else {
            this.kit = existingKit;
        }
    }

    public void open() {
        if (creating) {
            awaitingName = true;
            player.sendMessage(Component.empty());
            player.sendMessage(PREFIX
                    .append(Component.text("Type the kit ", GRAY))
                    .append(Component.text("ID", YELLOW, TextDecoration.BOLD))
                    .append(Component.text(" (one word, lowercase) in chat:", GRAY)));
            player.sendMessage(Component.text("    §8Example: §fswordsman"));
            player.sendMessage(Component.empty());
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 1f, 1.4f);

            Listener chatListener = new Listener() {
                @EventHandler
                public void onChat(io.papermc.paper.event.player.AsyncChatEvent event) {
                    if (!event.getPlayer().equals(player)) return;
                    if (!awaitingName) return;
                    event.setCancelled(true);
                    awaitingName = false;
                    HandlerList.unregisterAll(this);

                    String raw = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
                            .plainText().serialize(event.message());
                    String id = raw.trim().toLowerCase().replaceAll("[^a-z0-9_]", "");
                    if (id.isEmpty()) id = "kit";

                    kit = captureFullKit(player, id);
                    String finalId = id;
                    Bukkit.getScheduler().runTask(plugin, () -> promptDisplayName(finalId));
                }
            };
            plugin.getServer().getPluginManager().registerEvents(chatListener, plugin);
            return;
        }
        openEditor();
    }

    private void promptDisplayName(String kitId) {
        player.sendMessage(PREFIX
                .append(Component.text("Now type the ", GRAY))
                .append(Component.text("display name", YELLOW, TextDecoration.BOLD))
                .append(Component.text(" for kit '", GRAY))
                .append(Component.text(kitId, AQUA))
                .append(Component.text("':", GRAY)));
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 1f, 1.6f);

        final boolean[] handled = {false};
        Listener chatListener = new Listener() {
            @EventHandler
            public void onChat(io.papermc.paper.event.player.AsyncChatEvent event) {
                if (!event.getPlayer().equals(player)) return;
                if (handled[0]) return;
                handled[0] = true;
                event.setCancelled(true);
                HandlerList.unregisterAll(this);

                String displayName = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
                        .plainText().serialize(event.message()).trim();
                if (displayName.isEmpty()) displayName = kitId;
                kit.setDisplayName(displayName);
                Bukkit.getScheduler().runTask(plugin, () -> openEditor());
            }
        };
        plugin.getServer().getPluginManager().registerEvents(chatListener, plugin);
    }

    private void openEditor() {
        String title = creating ? "✎ New Kit: " + kit.getId() : "✎ Edit: " + kit.getId();
        inventory = Bukkit.createInventory(null, 54,
                Component.text(title, TextColor.color(0x55FF55), TextDecoration.BOLD));

        ItemStack pane = buildItem(Material.BLACK_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 9; i++) inventory.setItem(i, pane);
        for (int i = 27; i < 36; i++) inventory.setItem(i, pane);
        for (int i = 36; i < 45; i++) inventory.setItem(i, pane);
        for (int i = 45; i < 54; i++) inventory.setItem(i, pane);
        inventory.setItem(22, pane);

        // Title item
        inventory.setItem(4, buildItem(Material.NAME_TAG,
                "§e§l" + kit.getDisplayName(),
                "§7Kit ID: §f" + kit.getId(),
                "",
                "§7Drag items into the slots below",
                "§7to edit the kit contents.",
                "§8Hotbar: row 2 │ Armor: row 3 left │ Offhand: row 3 right"));

        // ── Row 1: Kit hotbar items ────────────────────────────────────────
        List<ItemStack> items = kit.getItems();
        for (int i = 0; i < 9; i++) {
            if (i < items.size() && items.get(i) != null && items.get(i).getType() != Material.AIR) {
                inventory.setItem(9 + i, items.get(i).clone());
            }
        }

        // ── Row 2: Armor + Offhand ─────────────────────────────────────────
        inventory.setItem(HELMET_SLOT,  kit.getHelmet()     != null ? kit.getHelmet().clone()     : placeholder(Material.GLASS_PANE, "§b⛑ Helmet",     "§8Drop an item here"));
        inventory.setItem(CHEST_SLOT,   kit.getChestplate() != null ? kit.getChestplate().clone() : placeholder(Material.GLASS_PANE, "§b🛡 Chestplate", "§8Drop an item here"));
        inventory.setItem(LEGS_SLOT,    kit.getLeggings()   != null ? kit.getLeggings().clone()   : placeholder(Material.GLASS_PANE, "§b⚔ Leggings",   "§8Drop an item here"));
        inventory.setItem(BOOTS_SLOT,   kit.getBoots()      != null ? kit.getBoots().clone()      : placeholder(Material.GLASS_PANE, "§b👢 Boots",      "§8Drop an item here"));
        inventory.setItem(OFFHAND_SLOT, kit.getOffhand()    != null ? kit.getOffhand().clone()    : placeholder(Material.GLASS_PANE, "§6⛨ Offhand",    "§8Drop an item here"));

        // Slot labels in row 3
        inventory.setItem(27, buildItem(Material.ORANGE_STAINED_GLASS_PANE, "§6↑ Helmet"));
        inventory.setItem(28, buildItem(Material.ORANGE_STAINED_GLASS_PANE, "§6↑ Chestplate"));
        inventory.setItem(29, buildItem(Material.ORANGE_STAINED_GLASS_PANE, "§6↑ Leggings"));
        inventory.setItem(30, buildItem(Material.ORANGE_STAINED_GLASS_PANE, "§6↑ Boots"));
        inventory.setItem(32, buildItem(Material.ORANGE_STAINED_GLASS_PANE, "§6↑ Offhand"));

        // ── Row 4: Color picker ────────────────────────────────────────────
        // Show 9 color swatches the admin can click to set the kit name color
        inventory.setItem(36, colorSwatch(0xFF5555, "Red",        kit.getNameColor()));
        inventory.setItem(37, colorSwatch(0xFF8800, "Orange",     kit.getNameColor()));
        inventory.setItem(38, colorSwatch(0xFFFF55, "Yellow",     kit.getNameColor()));
        inventory.setItem(39, colorSwatch(0x55FF55, "Green",      kit.getNameColor()));
        inventory.setItem(40, colorSwatch(0x55FFFF, "Aqua",       kit.getNameColor()));
        inventory.setItem(41, colorSwatch(0x5555FF, "Blue",       kit.getNameColor()));
        inventory.setItem(42, colorSwatch(0xFF55FF, "Pink",       kit.getNameColor()));
        inventory.setItem(43, colorSwatch(0xFFFFFF, "White",      kit.getNameColor()));
        inventory.setItem(44, colorSwatch(0xAAAAAA, "Gray",       kit.getNameColor()));

        // ── Row 5: Action buttons ─────────────────────────────────────────
        inventory.setItem(45, buildItem(Material.ARROW, "§7← Back to Kit List"));
        inventory.setItem(49, buildItem(Material.CHEST, "§a§l⬇ Capture Inventory",
                "§7Replace all kit contents with",
                "§7your current inventory, armor,",
                "§7and offhand. §cOverwrites everything!",
                "§8Click to capture"));
        inventory.setItem(53, buildItem(Material.LIME_DYE, "§a§l✓ Save Kit",
                "§7Save this kit to config.",
                "§7Stand display will auto-sync.",
                "§8Click to save"));

        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        player.openInventory(inventory);
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 1.2f);
    }

    /** Build a color-swatch item. Glows if it matches the current kit color. */
    private ItemStack colorSwatch(int hex, String label, int currentColor) {
        // Pick a stained glass pane color that visually matches
        Material mat = glassPaneForHex(hex);
        boolean selected = (hex == currentColor);
        String name = (selected ? "§l▶ " : "") + "§" + legacyColorCode(hex) + label + (selected ? " §7(current)" : "");
        ItemStack item = buildItem(mat, name, "§7Click to set kit name color");
        if (selected) {
            org.bukkit.inventory.meta.ItemMeta meta = item.getItemMeta();
            meta.addEnchant(org.bukkit.enchantments.Enchantment.UNBREAKING, 1, true);
            meta.addItemFlags(org.bukkit.inventory.ItemFlag.HIDE_ENCHANTS);
            item.setItemMeta(meta);
        }
        // Store hex in PDC for retrieval on click
        org.bukkit.inventory.meta.ItemMeta meta = item.getItemMeta();
        meta.getPersistentDataContainer().set(
                org.bukkit.NamespacedKey.fromString("thepit:swatch_color"),
                org.bukkit.persistence.PersistentDataType.INTEGER, hex);
        item.setItemMeta(meta);
        return item;
    }

    private static Material glassPaneForHex(int hex) {
        return switch (hex) {
            case 0xFF5555 -> Material.RED_STAINED_GLASS_PANE;
            case 0xFF8800 -> Material.ORANGE_STAINED_GLASS_PANE;
            case 0xFFFF55 -> Material.YELLOW_STAINED_GLASS_PANE;
            case 0x55FF55 -> Material.LIME_STAINED_GLASS_PANE;
            case 0x55FFFF -> Material.LIGHT_BLUE_STAINED_GLASS_PANE;
            case 0x5555FF -> Material.BLUE_STAINED_GLASS_PANE;
            case 0xFF55FF -> Material.MAGENTA_STAINED_GLASS_PANE;
            case 0xFFFFFF -> Material.WHITE_STAINED_GLASS_PANE;
            default       -> Material.GRAY_STAINED_GLASS_PANE;
        };
    }

    private static char legacyColorCode(int hex) {
        return switch (hex) {
            case 0xFF5555 -> 'c';
            case 0xFF8800 -> '6';
            case 0xFFFF55 -> 'e';
            case 0x55FF55 -> 'a';
            case 0x55FFFF -> 'b';
            case 0x5555FF -> '9';
            case 0xFF55FF -> 'd';
            case 0xFFFFFF -> 'f';
            default       -> '7';
        };
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (event.getInventory() != inventory) return;
        if (!(event.getWhoClicked() instanceof Player clicker) || !clicker.equals(player)) return;

        int slot = event.getRawSlot();

        // ── Color swatches (row 4, slots 36-44) ──────────────────────────
        if (slot >= 36 && slot <= 44) {
            event.setCancelled(true);
            ItemStack clicked = inventory.getItem(slot);
            if (clicked == null || !clicked.hasItemMeta()) return;
            Integer hex = clicked.getItemMeta().getPersistentDataContainer().get(
                    org.bukkit.NamespacedKey.fromString("thepit:swatch_color"),
                    org.bukkit.persistence.PersistentDataType.INTEGER);
            if (hex == null) return;
            kit.setNameColor(hex);
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.6f, 1.4f);
            // Refresh just the color row without closing
            readFromGui();
            player.closeInventory();
            Bukkit.getScheduler().runTaskLater(plugin, this::openEditor, 1L);
            return;
        }

        // Allow editable item slots
        if (EDITABLE_SLOTS.contains(slot)) {
            ItemStack current = inventory.getItem(slot);
            if (current != null && isPlaceholder(current)) inventory.setItem(slot, null);
            return;
        }

        // Allow player inventory (bottom half)
        if (slot >= 54) return;

        // Everything else locked
        event.setCancelled(true);

        switch (slot) {
            case 45 -> {
                readFromGui();
                player.closeInventory();
                Bukkit.getScheduler().runTaskLater(plugin, () -> new KitListGUI(plugin, player).open(), 1L);
            }
            case 49 -> {
                captureFromPlayer();
                player.sendMessage(PREFIX
                        .append(Component.text("✓ ", TextColor.color(0x55FF55), TextDecoration.BOLD))
                        .append(Component.text("Entire inventory captured!", GREEN))
                        .append(Component.text(" Hotbar, armor & offhand.", GRAY)));
                player.playSound(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, 1f, 1.4f);
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.6f, 1.8f);
                player.closeInventory();
                Bukkit.getScheduler().runTaskLater(plugin, this::openEditor, 1L);
            }
            case 53 -> {
                readFromGui();
                syncStandDisplay();
                cfg.addKit(kit);
                cfg.save();
                plugin.getKitManager().spawnAllStands();
                player.sendMessage(PREFIX
                        .append(Component.text("✓ ", TextColor.color(0x55FF55), TextDecoration.BOLD))
                        .append(Component.text("Kit ", GREEN))
                        .append(Component.text(kit.getDisplayName(), YELLOW, TextDecoration.BOLD))
                        .append(Component.text(" saved!", GREEN))
                        .append(Component.text(" Stand display synced.", GRAY)));
                player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.2f);
                player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_USE, 0.3f, 1.5f);
                player.closeInventory();
                Bukkit.getScheduler().runTaskLater(plugin, () -> new KitListGUI(plugin, player).open(), 1L);
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory() != inventory) return;
        if (!(event.getWhoClicked() instanceof Player clicker) || !clicker.equals(player)) return;
        for (int slot : event.getRawSlots()) {
            if (slot < 54 && !EDITABLE_SLOTS.contains(slot)) {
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

    // ── Read from GUI slots into kit ──────────────────────────────────────────

    private void readFromGui() {
        List<ItemStack> items = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            ItemStack item = inventory.getItem(9 + i);
            if (item != null && !item.getType().isAir() && !isPlaceholder(item)) items.add(item.clone());
            else items.add(null);
        }
        while (!items.isEmpty() && items.get(items.size() - 1) == null) items.remove(items.size() - 1);
        kit.setItems(items);
        kit.setHelmet(readSlot(HELMET_SLOT));
        kit.setChestplate(readSlot(CHEST_SLOT));
        kit.setLeggings(readSlot(LEGS_SLOT));
        kit.setBoots(readSlot(BOOTS_SLOT));
        kit.setOffhand(readSlot(OFFHAND_SLOT));
    }

    private ItemStack readSlot(int slot) {
        ItemStack item = inventory.getItem(slot);
        if (item != null && !item.getType().isAir() && !isPlaceholder(item)) return item.clone();
        return null;
    }

    private void syncStandDisplay() {
        List<ItemStack> items = kit.getItems();
        kit.setStandMainHand(items != null && !items.isEmpty() && items.get(0) != null ? items.get(0).getType() : null);
        kit.setStandOffHand(kit.getOffhand() != null ? kit.getOffhand().getType() : null);
        kit.setStandHelmet(kit.getHelmet() != null ? kit.getHelmet().getType() : null);
        kit.setStandChestplate(kit.getChestplate() != null ? kit.getChestplate().getType() : null);
        kit.setStandLeggings(kit.getLeggings() != null ? kit.getLeggings().getType() : null);
        kit.setStandBoots(kit.getBoots() != null ? kit.getBoots().getType() : null);
    }

    private void captureFromPlayer() {
        List<ItemStack> items = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            ItemStack item = player.getInventory().getItem(i);
            items.add(item != null && item.getType() != Material.AIR ? item.clone() : null);
        }
        while (!items.isEmpty() && items.get(items.size() - 1) == null) items.remove(items.size() - 1);
        kit.setItems(items);
        kit.setHelmet(cloneOrNull(player.getInventory().getHelmet()));
        kit.setChestplate(cloneOrNull(player.getInventory().getChestplate()));
        kit.setLeggings(cloneOrNull(player.getInventory().getLeggings()));
        kit.setBoots(cloneOrNull(player.getInventory().getBoots()));
        ItemStack off = player.getInventory().getItemInOffHand();
        kit.setOffhand(off.getType() != Material.AIR ? off.clone() : null);
    }

    static PitKit captureFullKit(Player player, String id) {
        PitKit kit = new PitKit(id);
        kit.setDisplayName(id);
        List<ItemStack> items = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            ItemStack item = player.getInventory().getItem(i);
            items.add(item != null && item.getType() != Material.AIR ? item.clone() : null);
        }
        while (!items.isEmpty() && items.get(items.size() - 1) == null) items.remove(items.size() - 1);
        kit.setItems(items);
        kit.setHelmet(cloneOrNull(player.getInventory().getHelmet()));
        kit.setChestplate(cloneOrNull(player.getInventory().getChestplate()));
        kit.setLeggings(cloneOrNull(player.getInventory().getLeggings()));
        kit.setBoots(cloneOrNull(player.getInventory().getBoots()));
        ItemStack off = player.getInventory().getItemInOffHand();
        kit.setOffhand(off.getType() != Material.AIR ? off.clone() : null);
        ItemStack main = player.getInventory().getItemInMainHand();
        if (main.getType() != Material.AIR) kit.setStandMainHand(main.getType());
        if (off.getType() != Material.AIR) kit.setStandOffHand(off.getType());
        if (player.getInventory().getHelmet() != null) kit.setStandHelmet(player.getInventory().getHelmet().getType());
        if (player.getInventory().getChestplate() != null) kit.setStandChestplate(player.getInventory().getChestplate().getType());
        if (player.getInventory().getLeggings() != null) kit.setStandLeggings(player.getInventory().getLeggings().getType());
        if (player.getInventory().getBoots() != null) kit.setStandBoots(player.getInventory().getBoots().getType());
        return kit;
    }

    private ItemStack placeholder(Material mat, String name, String... lore) {
        ItemStack item = buildItem(mat, name, lore);
        ItemMeta meta = item.getItemMeta();
        meta.getPersistentDataContainer().set(
                org.bukkit.NamespacedKey.fromString("thepit:placeholder"),
                org.bukkit.persistence.PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    private boolean isPlaceholder(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(
                org.bukkit.NamespacedKey.fromString("thepit:placeholder"),
                org.bukkit.persistence.PersistentDataType.BYTE);
    }

    private static ItemStack cloneOrNull(ItemStack item) {
        return item != null && item.getType() != Material.AIR ? item.clone() : null;
    }
}
