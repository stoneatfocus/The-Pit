package MCOasis.thePit;

import MCOasis.thePit.commands.PitCommand;
import MCOasis.thePit.hooks.PitPlaceholders;
import MCOasis.thePit.listeners.ArenaListener;
import MCOasis.thePit.listeners.DeathListener;
import MCOasis.thePit.listeners.KitStandListener;
import MCOasis.thePit.listeners.LootBeaconListener;
import MCOasis.thePit.listeners.SetupToolListener;
import MCOasis.thePit.managers.*;
import org.bukkit.plugin.java.JavaPlugin;

public final class ThePit extends JavaPlugin {

    private ConfigManager configManager;
    private KitManager kitManager;
    private StatsManager statsManager;
    private ArenaSession arenaSession;
    private ArenaListener arenaListener;
    private MessageManager messageManager;
    private LootBeaconManager lootBeaconManager;
    private LootBeaconListener lootBeaconListener;

    @Override
    public void onEnable() {
        // ── Managers ──────────────────────────────────────────────────────────
        configManager = new ConfigManager(this);
        configManager.load();

        messageManager = new MessageManager(this);
        messageManager.load();

        statsManager = new StatsManager(this);
        statsManager.load();

        kitManager   = new KitManager(this);
        arenaSession = new ArenaSession(this);
        lootBeaconManager = new LootBeaconManager(this);

        // ── Listeners ─────────────────────────────────────────────────────────
        arenaListener = new ArenaListener(this);
        lootBeaconListener = new LootBeaconListener(this);
        getServer().getPluginManager().registerEvents(arenaListener, this);
        DeathListener deathListener = new DeathListener(this, arenaListener);
        arenaListener.setDeathListener(deathListener);
        getServer().getPluginManager().registerEvents(deathListener, this);
        getServer().getPluginManager().registerEvents(new KitStandListener(this), this);
        getServer().getPluginManager().registerEvents(new SetupToolListener(this), this);
        getServer().getPluginManager().registerEvents(lootBeaconListener, this);

        // ── Commands ──────────────────────────────────────────────────────────
        PitCommand pitCmd = new PitCommand(this);
        getCommand("pit").setExecutor(pitCmd);
        getCommand("pit").setTabCompleter(pitCmd);

        // ── PlaceholderAPI ────────────────────────────────────────────────────
        if (getServer().getPluginManager().getPlugin("PlaceholderAPI") != null) {
            new PitPlaceholders(this).register();
            getLogger().info("PlaceholderAPI hooked successfully.");
        } else {
            getLogger().warning("PlaceholderAPI not found – placeholders will not work.");
        }

        // ── Spawn configured armor stands & loot beacons (1 tick delay) ──────
        getServer().getScheduler().runTaskLater(this, () -> {
            kitManager.spawnAllStands();
            lootBeaconManager.start();
        }, 1L);

        getLogger().info("ThePit enabled.");
    }

    @Override
    public void onDisable() {
        if (lootBeaconManager != null) lootBeaconManager.stop();
        if (kitManager != null) kitManager.removeAllStands();
        if (statsManager != null) statsManager.save();
        getLogger().info("ThePit disabled.");
    }

    // ── Accessors ─────────────────────────────────────────────────────────────

    public ConfigManager getCfg()                    { return configManager; }
    public KitManager    getKitManager()             { return kitManager;    }
    public StatsManager  getStats()                  { return statsManager;  }
    public ArenaSession  getArenaSession()           { return arenaSession;  }
    public ArenaListener getArenaListener()          { return arenaListener; }
    public MessageManager getMessages()              { return messageManager; }
    public LootBeaconManager getLootBeaconManager()  { return lootBeaconManager; }
    public LootBeaconListener getLootBeaconListener(){ return lootBeaconListener; }
}
