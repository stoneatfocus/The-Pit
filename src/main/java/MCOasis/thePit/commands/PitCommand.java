package MCOasis.thePit.commands;

import MCOasis.thePit.ThePit;
import MCOasis.thePit.gui.AdminGUI;
import MCOasis.thePit.listeners.LootBeaconListener;
import MCOasis.thePit.managers.ConfigManager;
import MCOasis.thePit.managers.StatsManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.command.*;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.NotNull;

import java.util.*;
import java.util.stream.Collectors;

public class PitCommand implements CommandExecutor, TabCompleter {

    private final ThePit plugin;
    private final ConfigManager cfg;
    private final StatsManager stats;

    // ── Shared style constants ────────────────────────────────────────────────
    public static final TextColor GOLD      = TextColor.color(0xFFAA00);
    public static final TextColor YELLOW    = TextColor.color(0xFFFF55);
    public static final TextColor AQUA      = TextColor.color(0x55FFFF);
    public static final TextColor GREEN     = TextColor.color(0x55FF55);
    public static final TextColor RED       = TextColor.color(0xFF5555);
    public static final TextColor GRAY      = TextColor.color(0xAAAAAA);
    public static final TextColor DARK_GRAY = TextColor.color(0x555555);
    public static final TextColor WHITE     = TextColor.color(0xFFFFFF);
    public static final TextColor ORANGE    = TextColor.color(0xFF6600);

    public static final Component PREFIX =
            Component.text("  ", DARK_GRAY)
                    .append(Component.text("⚔", ORANGE))
                    .append(Component.text(" ThePit ", GOLD, TextDecoration.BOLD))
                    .append(Component.text("│ ", DARK_GRAY).decoration(TextDecoration.BOLD, false));

    // ── Persistent data keys ──────────────────────────────────────────────────
    private static final NamespacedKey KEY_SETUP_TOOL  = NamespacedKey.fromString("thepit:setup_tool");
    private static final NamespacedKey KEY_NOFALL_TOOL = NamespacedKey.fromString("thepit:nofall_tool");
    private static final NamespacedKey KEY_ADMIN_ITEM  = NamespacedKey.fromString("thepit:admin_item");

    public PitCommand(ThePit plugin) {
        this.plugin = plugin;
        this.cfg = plugin.getCfg();
        this.stats = plugin.getStats();
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, String[] args) {
        if (!sender.hasPermission("thepit.admin")) {
            sender.sendMessage(PREFIX.append(Component.text("No permission.", RED)));
            return true;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage(PREFIX.append(Component.text("Only players can use this.", RED)));
            return true;
        }

        if (args.length == 0) {
            // Give admin item
            giveAdminItem(player);
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "pos1"       -> handlePos(player, 1);
            case "pos2"       -> handlePos(player, 2);
            case "setrespawn" -> handleSetRespawn(player);
            case "reload"     -> handleReload(player);
            case "tool"       -> giveSetupTool(player);
            case "nofalltool" -> giveNoFallTool(player);
            case "giveitems"  -> giveCustomItems(player);
            case "stats"      -> handleStats(player, args);
            case "resetstats" -> handleResetStats(player, args);
            case "help"       -> sendHelp(player);
            default -> sender.sendMessage(PREFIX.append(Component.text("Unknown sub-command. Use ", RED))
                    .append(Component.text("/pit help", YELLOW)));
        }
        return true;
    }

    // ── Admin Item ────────────────────────────────────────────────────────────

    public static void giveAdminItem(Player player) {
        ItemStack item = createAdminItem();
        player.getInventory().addItem(item);
        player.sendMessage(PREFIX
                .append(Component.text("Admin menu item ", AQUA))
                .append(Component.text("given! ", GREEN))
                .append(Component.text("Right-click", YELLOW, TextDecoration.BOLD))
                .append(Component.text(" to open the setup GUI.", GRAY)));
        player.playSound(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, 1f, 1.4f);
    }

    public static ItemStack createAdminItem() {
        ItemStack item = new ItemStack(Material.NETHER_STAR);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text("⚔ ThePit Admin", GOLD, TextDecoration.BOLD)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(
                Component.empty(),
                Component.text("  Right-Click ", YELLOW, TextDecoration.BOLD)
                        .append(Component.text("→ Open setup GUI", GRAY))
                        .decoration(TextDecoration.ITALIC, false),
                Component.empty(),
                Component.text("  ThePit Admin Menu", DARK_GRAY)
                        .decoration(TextDecoration.ITALIC, false)
        ));
        meta.addEnchant(Enchantment.UNBREAKING, 1, true);
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        meta.getPersistentDataContainer().set(KEY_ADMIN_ITEM, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    public static boolean isAdminItem(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(KEY_ADMIN_ITEM, PersistentDataType.BYTE);
    }

    // ── Pos1 / Pos2 ──────────────────────────────────────────────────────────

    private void handlePos(Player player, int corner) {
        Location loc = player.getLocation().toBlockLocation();
        if (corner == 1) cfg.setArenaMin(loc); else cfg.setArenaMax(loc);
        cfg.setPitWorldName(loc.getWorld().getName());
        cfg.save();
        player.sendMessage(PREFIX
                .append(Component.text("Position " + corner, AQUA, TextDecoration.BOLD))
                .append(Component.text(" set to ", GREEN))
                .append(formatLoc(loc)));
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, corner == 1 ? 1.0f : 1.4f);
    }

    // ── Respawn ───────────────────────────────────────────────────────────────

    private void handleSetRespawn(Player player) {
        Location loc = player.getLocation();
        cfg.setRespawnPoint(loc);
        cfg.save();
        player.sendMessage(PREFIX
                .append(Component.text("Respawn point ", GREEN))
                .append(Component.text("set to ", GRAY))
                .append(formatLoc(loc)));
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 1f, 1.2f);
    }

    // ── Reload ────────────────────────────────────────────────────────────────

    private void handleReload(Player player) {
        cfg.load();
        stats.load();
        plugin.getMessages().load();
        plugin.getLootBeaconManager().reload();
        player.sendMessage(PREFIX.append(Component.text("Configuration reloaded!", GREEN)));
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.2f);
    }

    // ── Setup Tool (entry blocks) ─────────────────────────────────────────────

    public static void giveSetupTool(Player player) {
        player.getInventory().addItem(createSetupTool());
        player.sendMessage(PREFIX
                .append(Component.text("Entry block tool ", AQUA))
                .append(Component.text("given! ", GREEN))
                .append(Component.text("R-click", YELLOW, TextDecoration.BOLD))
                .append(Component.text(" = add, ", GRAY))
                .append(Component.text("L-click", YELLOW, TextDecoration.BOLD))
                .append(Component.text(" = remove.", GRAY)));
        player.playSound(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, 1f, 1.4f);
    }

    public static ItemStack createSetupTool() {
        ItemStack tool = new ItemStack(Material.BLAZE_ROD);
        ItemMeta meta = tool.getItemMeta();
        meta.displayName(Component.text("⚔ Entry Block Tool", GOLD, TextDecoration.BOLD)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(
                Component.empty(),
                Component.text("  Right-Click ", YELLOW, TextDecoration.BOLD)
                        .append(Component.text("→ Add entry block", GRAY))
                        .decoration(TextDecoration.ITALIC, false),
                Component.text("  Left-Click  ", YELLOW, TextDecoration.BOLD)
                        .append(Component.text("→ Remove entry block", GRAY))
                        .decoration(TextDecoration.ITALIC, false),
                Component.empty()
        ));
        meta.addEnchant(Enchantment.UNBREAKING, 1, true);
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        meta.getPersistentDataContainer().set(KEY_SETUP_TOOL, PersistentDataType.BYTE, (byte) 1);
        tool.setItemMeta(meta);
        return tool;
    }

    public static boolean isSetupTool(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(KEY_SETUP_TOOL, PersistentDataType.BYTE);
    }

    // ── No-Fall Tool ──────────────────────────────────────────────────────────

    public static void giveNoFallTool(Player player) {
        player.getInventory().addItem(createNoFallTool());
        player.sendMessage(PREFIX
                .append(Component.text("No-fall block tool ", TextColor.color(0xAA55FF)))
                .append(Component.text("given! ", GREEN))
                .append(Component.text("R-click", YELLOW, TextDecoration.BOLD))
                .append(Component.text(" = add, ", GRAY))
                .append(Component.text("L-click", YELLOW, TextDecoration.BOLD))
                .append(Component.text(" = remove.", GRAY)));
        player.playSound(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, 1f, 1.4f);
    }

    public static ItemStack createNoFallTool() {
        ItemStack tool = new ItemStack(Material.BREEZE_ROD);
        ItemMeta meta = tool.getItemMeta();
        meta.displayName(Component.text("⚔ No-Fall Block Tool", TextColor.color(0xAA55FF), TextDecoration.BOLD)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(
                Component.empty(),
                Component.text("  Right-Click ", YELLOW, TextDecoration.BOLD)
                        .append(Component.text("→ Add no-fall block", GRAY))
                        .decoration(TextDecoration.ITALIC, false),
                Component.text("  Left-Click  ", YELLOW, TextDecoration.BOLD)
                        .append(Component.text("→ Remove no-fall block", GRAY))
                        .decoration(TextDecoration.ITALIC, false),
                Component.empty()
        ));
        meta.addEnchant(Enchantment.UNBREAKING, 1, true);
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        meta.getPersistentDataContainer().set(KEY_NOFALL_TOOL, PersistentDataType.BYTE, (byte) 1);
        tool.setItemMeta(meta);
        return tool;
    }

    public static boolean isNoFallTool(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(KEY_NOFALL_TOOL, PersistentDataType.BYTE);
    }

    // ── Stats ─────────────────────────────────────────────────────────────────

    private void handleStats(Player sender, String[] args) {
        Player target = args.length >= 2 ? plugin.getServer().getPlayer(args[1]) : sender;
        if (target == null) { sender.sendMessage(PREFIX.append(Component.text("Player not found.", RED))); return; }
        UUID uuid = target.getUniqueId();
        sender.sendMessage(Component.empty());
        sender.sendMessage(PREFIX.append(Component.text("Stats for ", GOLD))
                .append(Component.text(target.getName(), YELLOW, TextDecoration.BOLD)));
        sender.sendMessage(Component.text("  ─────────────────────────────", DARK_GRAY));
        statLine(sender, "⚔ Kills",       String.valueOf(stats.getKills(uuid)));
        statLine(sender, "☠ Deaths",      String.valueOf(stats.getDeaths(uuid)));
        statLine(sender, "✧ K/D",         String.valueOf(stats.getKD(uuid)));
        statLine(sender, "🔥 Streak",     String.valueOf(stats.getStreak(uuid)));
        statLine(sender, "⭐ Best",        String.valueOf(stats.getBestStreak(uuid)));
        sender.sendMessage(Component.empty());
    }

    private void statLine(CommandSender sender, String label, String value) {
        sender.sendMessage(Component.text("  " + label + ": ", GRAY)
                .append(Component.text(value, YELLOW, TextDecoration.BOLD)));
    }

    private void handleResetStats(Player sender, String[] args) {
        if (args.length < 2) { sender.sendMessage(PREFIX.append(Component.text("Usage: /pit resetstats <player>", RED))); return; }
        Player target = plugin.getServer().getPlayer(args[1]);
        if (target == null) { sender.sendMessage(PREFIX.append(Component.text("Player not found.", RED))); return; }
        stats.resetPlayer(target.getUniqueId());
        sender.sendMessage(PREFIX.append(Component.text("Stats reset for ", GREEN)).append(Component.text(target.getName(), YELLOW)));
        sender.playSound(sender.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 0.8f);
    }

    // ── Help ──────────────────────────────────────────────────────────────────

    private void sendHelp(Player player) {
        player.sendMessage(Component.empty());
        player.sendMessage(Component.text("  ⚔ ThePit Commands", GOLD, TextDecoration.BOLD));
        player.sendMessage(Component.text("  ─────────────────────────────", DARK_GRAY));
        helpLine(player, "/pit",               "Get the admin menu item");
        helpLine(player, "/pit pos1",          "Set arena corner 1");
        helpLine(player, "/pit pos2",          "Set arena corner 2");
        helpLine(player, "/pit setrespawn",    "Set the respawn location");
        helpLine(player, "/pit tool",          "Get the entry-block tool");
        helpLine(player, "/pit nofalltool",    "Get the no-fall-damage block tool");
        helpLine(player, "/pit reload",        "Reload configuration");
        helpLine(player, "/pit stats [name]",  "View player stats");
        helpLine(player, "/pit resetstats <name>", "Reset player stats");
        helpLine(player, "/pit giveitems",     "Give custom items to players");
        player.sendMessage(Component.empty());
    }

    private void helpLine(Player player, String cmd, String desc) {
        player.sendMessage(Component.text("  " + cmd + " ", YELLOW).append(Component.text("– " + desc, GRAY)));
    }

    // ── Custom Items ──────────────────────────────────────────────────────────

    public static void giveCustomItems(Player player) {
        player.getInventory().addItem(LootBeaconListener.createDashPearl());
        player.getInventory().addItem(LootBeaconListener.createFlameChargeItem());
        player.getInventory().addItem(LootBeaconListener.createFreezeBombItem());
        player.getInventory().addItem(LootBeaconListener.createSurpriseEggItem());

        player.sendMessage(Component.empty());
        player.sendMessage(PREFIX.append(Component.text("Custom items given:", GOLD, TextDecoration.BOLD)));
        player.sendMessage(Component.text("  ✦ ", TextColor.color(0x55FFFF))
                .append(Component.text("Dash Pearl", TextColor.color(0xAA00AA), TextDecoration.BOLD))
                .append(Component.text(" — forward burst dash", GRAY)).decoration(TextDecoration.ITALIC, false));
        player.sendMessage(Component.text("  ✦ ", TextColor.color(0xFF6600))
                .append(Component.text("Flame Charge", TextColor.color(0xFF4400), TextDecoration.BOLD))
                .append(Component.text(" — ignite enemies on hit", GRAY)).decoration(TextDecoration.ITALIC, false));
        player.sendMessage(Component.text("  ✦ ", TextColor.color(0x55FFFF))
                .append(Component.text("Freeze Bomb", TextColor.color(0x00AAFF), TextDecoration.BOLD))
                .append(Component.text(" — AoE slow & root", GRAY)).decoration(TextDecoration.ITALIC, false));
        player.sendMessage(Component.text("  ✦ ", TextColor.color(0x55FF55))
                .append(Component.text("Surprise Egg", TextColor.color(0xFFAA00), TextDecoration.BOLD))
                .append(Component.text(" — summon a random mob ally", GRAY)).decoration(TextDecoration.ITALIC, false));
        player.sendMessage(Component.empty());

        player.playSound(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, 1f, 1.6f);
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.6f, 1.8f);
    }

    // ── Utility ───────────────────────────────────────────────────────────────

    public static Component formatLoc(Location loc) {
        return Component.text(String.format("(%d, %d, %d) %s",
                loc.getBlockX(), loc.getBlockY(), loc.getBlockZ(),
                loc.getWorld().getName()), AQUA);
    }

    // ── Tab Complete ──────────────────────────────────────────────────────────

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                      @NotNull String alias, String[] args) {
        if (!sender.hasPermission("thepit.admin")) return Collections.emptyList();
        if (args.length == 1) {
            return filter(args[0], "pos1", "pos2", "setrespawn", "tool", "nofalltool",
                    "reload", "stats", "resetstats", "help", "giveitems");
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("stats") || args[0].equalsIgnoreCase("resetstats")))
            return null;
        return Collections.emptyList();
    }

    private List<String> filter(String input, String... options) {
        String lower = input.toLowerCase();
        return Arrays.stream(options).filter(s -> s.startsWith(lower)).sorted().collect(Collectors.toList());
    }
}
