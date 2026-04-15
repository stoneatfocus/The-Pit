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
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static MCOasis.thePit.commands.PitCommand.*;
import static MCOasis.thePit.gui.AdminGUI.*;

/**
 * GUI that lists all kits. Click a kit to edit it, or click "Create Kit" to
 * create a new one from current inventory.
 *
 * Layout (6 rows = 54):
 *   Row 0: border
 *   Rows 1-3: kit slots (up to 27 kits)
 *   Row 4: border
 *   Row 5: [45] ← Back  [49] + Create Kit
 */
public class KitListGUI implements Listener {

    private final ThePit plugin;
    private final Player player;
    private final ConfigManager cfg;
    private Inventory inventory;
    private final List<String> kitIds = new ArrayList<>();

    public KitListGUI(ThePit plugin, Player player) {
        this.plugin = plugin;
        this.player = player;
        this.cfg = plugin.getCfg();
    }

    public void open() {
        inventory = Bukkit.createInventory(null, 54,
                Component.text("⚔ Kit Manager", TextColor.color(0x55FFFF), TextDecoration.BOLD));

        // Border
        ItemStack pane = buildItem(Material.BLACK_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 9; i++) inventory.setItem(i, pane);
        for (int i = 36; i < 45; i++) inventory.setItem(i, pane);
        for (int i = 45; i < 54; i++) inventory.setItem(i, pane);

        // Populate kits into rows 1-3 (slots 9-35)
        kitIds.clear();
        Map<String, PitKit> kits = cfg.getKits();
        int slot = 9;
        for (Map.Entry<String, PitKit> entry : kits.entrySet()) {
            if (slot > 35) break;
            PitKit kit = entry.getValue();
            kitIds.add(entry.getKey());

            Material icon = kit.getStandMainHand() != null ? kit.getStandMainHand() : Material.STONE_SWORD;
            ItemStack item = buildItem(icon,
                    "§e§l" + kit.getDisplayName(),
                    "§7ID: §f" + kit.getId(),
                    "§7Items: §f" + kit.getItems().size(),
                    "",
                    "§a▸ Left-click to edit",
                    "§c▸ Right-click to delete");
            inventory.setItem(slot, item);
            slot++;
        }

        // Back button
        inventory.setItem(45, buildItem(Material.ARROW, "§7← Back to Admin"));

        // Create new kit
        inventory.setItem(49, buildItem(Material.EMERALD, "§a§l+ Create Kit",
                "§7Creates a kit from your current",
                "§7inventory & equipped armor.",
                "",
                "§8You'll be prompted for a name."));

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
            // Back
            player.closeInventory();
            Bukkit.getScheduler().runTaskLater(plugin, () -> new AdminGUI(plugin, player).open(), 1L);
            return;
        }

        if (slot == 49) {
            // Create kit — open the kit editor in "create" mode
            player.closeInventory();
            Bukkit.getScheduler().runTaskLater(plugin, () -> new KitEditorGUI(plugin, player, null).open(), 1L);
            return;
        }

        // Kit slot (9-35)
        if (slot >= 9 && slot <= 35) {
            int index = slot - 9;
            if (index >= kitIds.size()) return;
            String kitId = kitIds.get(index);
            PitKit kit = cfg.getKit(kitId);
            if (kit == null) return;

            if (event.isRightClick()) {
                // Delete kit
                cfg.removeKit(kitId);
                cfg.save();
                player.sendMessage(PREFIX
                        .append(Component.text("Kit ", RED))
                        .append(Component.text(kitId, YELLOW, TextDecoration.BOLD))
                        .append(Component.text(" deleted.", RED)));
                player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_BREAK, 0.5f, 1.2f);
                player.closeInventory();
                Bukkit.getScheduler().runTaskLater(plugin, () -> new KitListGUI(plugin, player).open(), 1L);
            } else {
                // Edit kit
                player.closeInventory();
                Bukkit.getScheduler().runTaskLater(plugin, () -> new KitEditorGUI(plugin, player, kit).open(), 1L);
            }
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getInventory() != inventory) return;
        HandlerList.unregisterAll(this);
    }
}

