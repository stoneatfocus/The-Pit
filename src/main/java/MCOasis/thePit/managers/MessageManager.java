package MCOasis.thePit.managers;

import MCOasis.thePit.ThePit;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Sound;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Loads all player-facing messages and sounds from messages.yml.
 * Provides helper methods to send formatted messages and play sounds.
 */
public class MessageManager {

    private final ThePit plugin;
    private final File file;
    private FileConfiguration cfg;

    public MessageManager(ThePit plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "messages.yml");
    }

    public void load() {
        if (!file.exists()) {
            plugin.saveResource("messages.yml", false);
        }
        cfg = YamlConfiguration.loadConfiguration(file);
    }

    public void save() {
        try { cfg.save(file); } catch (IOException e) { e.printStackTrace(); }
    }

    public FileConfiguration raw() { return cfg; }

    // ── Getters ───────────────────────────────────────────────────────────────

    public String getString(String path, String def) {
        return cfg.getString(path, def);
    }

    public String getString(String path) {
        return cfg.getString(path, "");
    }

    public List<String> getStringList(String path) {
        return cfg.getStringList(path);
    }

    // ── Message sending ───────────────────────────────────────────────────────

    /**
     * Send a configurable message to a player. Supports & color codes.
     * Use {key} placeholders in the message, replaced by varargs pairs: key, value, key, value...
     */
    public void send(Player player, String path, String... replacements) {
        String raw = getString(path);
        if (raw == null || raw.isEmpty()) return;
        for (int i = 0; i + 1 < replacements.length; i += 2) {
            raw = raw.replace("{" + replacements[i] + "}", replacements[i + 1]);
        }
        player.sendMessage(colorize(raw));
    }

    /**
     * Send a random message from a list path.
     */
    public void sendRandom(Player player, String listPath, String prefixPath, String colorPath, String... replacements) {
        List<String> list = getStringList(listPath);
        if (list.isEmpty()) return;
        String picked = list.get(ThreadLocalRandom.current().nextInt(list.size()));
        for (int i = 0; i + 1 < replacements.length; i += 2) {
            picked = picked.replace("{" + replacements[i] + "}", replacements[i + 1]);
        }
        String prefix = getString(prefixPath, "");
        String color = getString(colorPath, "");
        player.sendMessage(colorize(prefix + color + picked));
    }

    /**
     * Play a configurable sound. Format: SOUND_NAME:volume:pitch
     */
    public void playSound(Player player, String path) {
        String raw = getString(path, "NONE");
        if (raw.equalsIgnoreCase("NONE") || raw.isEmpty()) return;
        String[] parts = raw.split(":");
        try {
            Sound sound = Sound.valueOf(parts[0].toUpperCase());
            float volume = parts.length > 1 ? Float.parseFloat(parts[1]) : 1f;
            float pitch = parts.length > 2 ? Float.parseFloat(parts[2]) : 1f;
            player.playSound(player.getLocation(), sound, volume, pitch);
        } catch (Exception e) {
            plugin.getLogger().warning("Invalid sound in messages.yml at " + path + ": " + raw);
        }
    }

    /**
     * Play a sound with a tick delay.
     */
    public void playSoundDelayed(Player player, String path, long delayTicks) {
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> playSound(player, path), delayTicks);
    }

    // ── Colorize ──────────────────────────────────────────────────────────────

    public static Component colorize(String text) {
        if (text == null || text.isEmpty()) return Component.empty();
        String s = text.replace('&', '§');
        return Component.text("").append(LegacyComponentSerializer.legacySection().deserialize(s));
    }

    /**
     * Build a rainbow-colored component for custom item names.
     */
    public static Component rainbow(String text) {
        int[] colors = {
                0xFF5555, 0xFF8855, 0xFFFF55, 0x55FF55,
                0x55FFFF, 0x5555FF, 0xFF55FF
        };
        Component result = Component.empty();
        int idx = 0;
        for (char c : text.toCharArray()) {
            if (c == ' ') {
                result = result.append(Component.text(' '));
            } else {
                result = result.append(
                        Component.text(c, TextColor.color(colors[idx % colors.length]), TextDecoration.BOLD)
                                .decoration(TextDecoration.ITALIC, false)
                );
                idx++;
            }
        }
        return result;
    }
}

