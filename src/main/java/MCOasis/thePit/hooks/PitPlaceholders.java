package MCOasis.thePit.hooks;

import MCOasis.thePit.ThePit;
import MCOasis.thePit.managers.StatsManager;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.UUID;

/**
 * ── Per-player (requires a player context) ───────────────────────────────────
 *   %thepit_kills%               kills
 *   %thepit_deaths%              deaths
 *   %thepit_kd%                  K/D ratio
 *   %thepit_streak%              current streak
 *   %thepit_best_streak%         best streak ever
 *   %thepit_kit%                 selected kit name
 *   %thepit_rank%                leaderboard position by kills
 *
 * ── Global leaderboard (work for ANY player / hologram) ──────────────────────
 *   %thepit_top_kills_name_1%    name of #1 player by kills        (1-10)
 *   %thepit_top_kills_1%         kill count of #1 player           (1-10)
 *   %thepit_top_deaths_name_1%   name of #1 player by deaths       (1-10)
 *   %thepit_top_deaths_1%        death count of #1 player          (1-10)
 *   %thepit_top_streak_name_1%   name of #1 player by best streak  (1-10)
 *   %thepit_top_streak_1%        best streak of #1 player          (1-10)
 *   %thepit_top_kd_name_1%       name of #1 player by K/D          (1-10)
 *   %thepit_top_kd_1%            K/D of #1 player                  (1-10)
 */
public class PitPlaceholders extends PlaceholderExpansion {

    private final ThePit plugin;

    public PitPlaceholders(ThePit plugin) {
        this.plugin = plugin;
    }

    @Override public @NotNull String getIdentifier() { return "thepit"; }
    @Override public @NotNull String getAuthor()     { return "MCOasis"; }
    @Override public @NotNull String getVersion()    { return plugin.getDescription().getVersion(); }
    @Override public boolean persist()               { return true; }

    @Override
    public String onRequest(OfflinePlayer player, @NotNull String params) {
        StatsManager stats = plugin.getStats();
        String p = params.toLowerCase();

        // ── Global leaderboard placeholders (no player context needed) ────
        if (p.startsWith("top_")) {
            return resolveLeaderboard(p.substring(4), stats);
        }

        // ── Per-player placeholders ───────────────────────────────────────
        if (player == null) return "0";

        return switch (p) {
            case "kills"       -> String.valueOf(stats.getKills(player.getUniqueId()));
            case "deaths"      -> String.valueOf(stats.getDeaths(player.getUniqueId()));
            case "kd"          -> String.valueOf(stats.getKD(player.getUniqueId()));
            case "streak"      -> String.valueOf(stats.getStreak(player.getUniqueId()));
            case "best_streak" -> String.valueOf(stats.getBestStreak(player.getUniqueId()));
            case "kit"         -> {
                String kitId = plugin.getKitManager().getPlayerKit(player.getUniqueId());
                if (kitId == null) yield "None";
                var kit = plugin.getCfg().getKit(kitId);
                yield kit != null ? kit.getDisplayName() : kitId;
            }
            case "rank" -> {
                int myKills = stats.getKills(player.getUniqueId());
                int rank = 1;
                for (var entry : stats.getAllKills().entrySet()) {
                    if (!entry.getKey().equals(player.getUniqueId()) && entry.getValue() > myKills) rank++;
                }
                yield String.valueOf(rank);
            }
            default -> null;
        };
    }

    /**
     * Parses "kills_name_1", "kills_1", "deaths_name_3", "kd_2", etc.
     * and returns the appropriate leaderboard value.
     */
    private String resolveLeaderboard(String rest, StatsManager stats) {
        // Determine category
        String category;
        String remainder;
        if (rest.startsWith("kills_"))  { category = "kills";  remainder = rest.substring(6); }
        else if (rest.startsWith("deaths_")) { category = "deaths"; remainder = rest.substring(7); }
        else if (rest.startsWith("streak_")) { category = "streak"; remainder = rest.substring(7); }
        else if (rest.startsWith("kd_"))     { category = "kd";     remainder = rest.substring(3); }
        else return null;

        // Name or value?
        boolean wantName = remainder.startsWith("name_");
        String posStr = wantName ? remainder.substring(5) : remainder;

        int pos;
        try { pos = Integer.parseInt(posStr); }
        catch (NumberFormatException e) { return null; }
        if (pos < 1 || pos > 10) return null;

        List<UUID> top = switch (category) {
            case "kills"  -> stats.getTopKills(10);
            case "deaths" -> stats.getTopDeaths(10);
            case "streak" -> stats.getTopBestStreak(10);
            case "kd"     -> stats.getTopKD(10);
            default       -> List.of();
        };

        int idx = pos - 1;
        if (idx >= top.size()) return wantName ? "—" : "0";

        UUID uuid = top.get(idx);

        if (wantName) {
            String name = Bukkit.getOfflinePlayer(uuid).getName();
            return name != null ? name : "Unknown";
        }

        return switch (category) {
            case "kills"  -> String.valueOf(stats.getKills(uuid));
            case "deaths" -> String.valueOf(stats.getDeaths(uuid));
            case "streak" -> String.valueOf(stats.getBestStreak(uuid));
            case "kd"     -> String.valueOf(stats.getKD(uuid));
            default       -> "0";
        };
    }
}
