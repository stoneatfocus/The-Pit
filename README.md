# The Pit

A Paper plugin for a PvP Pit in lobby servers. Players jump in, pick a kit, fight, and respawn instantly.

## Features
- **Arena Setup**: Define the pit with two corner positions. World-specific and WorldGuard-aware.
- **Entry Blocks**: Walk through designated blocks to receive your kit and enter the arena.
- **Kit Stands**: Armor stands display each kit visually. Right-click to switch kits.
- **Instant Respawn**: Players killed in the arena skip the death screen and teleport back fully reset.
- **Loot Beacons**: Floating items that grant custom loot on pickup with configurable cooldowns.
- **Custom Items**: Dash Pearl, Flame Charge, Freeze Bomb, and Surprise Egg - each with unique combat effects.
- **No-Fall Blocks**: Mark specific blocks to cancel fall damage on landing.
- **Stats & Leaderboards**: Kills, deaths, K/D, and streaks tracked per player with PlaceholderAPI support.
- **Admin GUI**: Full setup through a single in-game menu.

## Commands
* `/pit` - Get the admin menu item (Nether Star, right-click to open GUI).
* `/pit pos1` - Set arena corner 1 at your location.
* `/pit pos2` - Set arena corner 2 at your location.
* `/pit setrespawn` - Set the respawn point at your location.
* `/pit tool` - Get the entry block setup tool.
* `/pit nofalltool` - Get the no-fall block setup tool.
* `/pit giveitems` - Give all custom items for testing.
* `/pit stats <player>` - View a player's stats.
* `/pit resetstats <player>` - Reset a player's stats.
* `/pit reload` - Reload config without restarting.
* `/pit help` - Show all commands.

All commands require `thepit.admin` (default: op).

## Setup Guide
1. **Define the Arena**: Go to one corner of your pit and run `/pit pos1`, then the opposite corner and run `/pit pos2`.
2. **Set Respawn**: Stand at the respawn point and run `/pit setrespawn`.
3. **Entry Blocks**: Run `/pit tool`. Right-click blocks to mark them as entry triggers - players get their kit when passing through. Left-click to remove.
4. **No-Fall Blocks**: Run `/pit nofalltool`. Right-click blocks where fall damage should be cancelled. Left-click to remove.
5. **Kit Stands**: Open the Admin GUI → **Stands** → place armor stands in the world.
6. **Configure Kits**: Admin GUI → **Kits** → edit slots by dragging items in. Click **Capture** to snapshot your full inventory as the kit. Armor stand display syncs automatically.
7. **Loot Beacons**: Admin GUI → **Beacons** → create a beacon, set cooldown, drag items from your inventory into the loot table.

## Leaderboards (PlaceholderAPI)

| Placeholder | Description |
|---|---|
| `%thepit_kills%` | Player's kill count |
| `%thepit_deaths%` | Player's death count |
| `%thepit_kd%` | Player's K/D ratio |
| `%thepit_streak%` | Current kill streak |
| `%thepit_best_streak%` | All-time best streak |
| `%thepit_kit%` | Selected kit name |
| `%thepit_rank%` | Leaderboard rank by kills |
| `%thepit_top_kills_name_1%` | Name of #1 player by kills (1–10) |
| `%thepit_top_kills_1%` | Kill count of #1 player (1–10) |
| `%thepit_top_kd_name_1%` | Name of #1 player by K/D (1–10) |
| `%thepit_top_streak_name_1%` | Name of #1 player by best streak (1–10) |

Replace `_1` with `_2` through `_10` for full top-10. Same pattern applies for `_deaths` and `_streak` variants.

**Example Hologram:**
```
⚔ Top Kills
#1 %thepit_top_kills_name_1% - %thepit_top_kills_1%
#2 %thepit_top_kills_name_2% - %thepit_top_kills_2%
#3 %thepit_top_kills_name_3% - %thepit_top_kills_3%
```
