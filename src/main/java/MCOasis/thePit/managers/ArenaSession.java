package MCOasis.thePit.managers;

import MCOasis.thePit.ThePit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Stores a snapshot of each player's inventory before they enter the arena,
 * so it can be restored when they leave or respawn.
 */
public class ArenaSession {

    private final ThePit plugin;
    // uuid -> inventory contents snapshot
    private final Map<UUID, ItemStack[]> inventorySnapshot = new HashMap<>();
    private final Map<UUID, ItemStack[]> armorSnapshot     = new HashMap<>();
    private final Map<UUID, ItemStack>   offHandSnapshot   = new HashMap<>();

    public ArenaSession(ThePit plugin) {
        this.plugin = plugin;
    }

    public void snapshotInventory(Player player) {
        UUID uuid = player.getUniqueId();
        // Only snapshot once — never overwrite the original pre-arena inventory.
        // This prevents respawns from replacing the real snapshot with kit contents.
        if (inventorySnapshot.containsKey(uuid)) return;

        inventorySnapshot.put(uuid, copyContents(player.getInventory().getContents()));
        armorSnapshot.put(uuid,     copyContents(player.getInventory().getArmorContents()));
        ItemStack offHand = player.getInventory().getItemInOffHand();
        offHandSnapshot.put(uuid, offHand.clone());
    }

    public void restoreInventory(Player player) {
        UUID uuid = player.getUniqueId();
        if (!inventorySnapshot.containsKey(uuid)) return;

        player.getInventory().clear();
        player.getInventory().setContents(copyContents(inventorySnapshot.get(uuid)));
        player.getInventory().setArmorContents(copyContents(armorSnapshot.get(uuid)));
        ItemStack offHand = offHandSnapshot.get(uuid);
        if (offHand != null) player.getInventory().setItemInOffHand(offHand.clone());

        player.updateInventory();
        clearSnapshot(uuid);
    }

    public boolean hasSnapshot(UUID uuid) {
        return inventorySnapshot.containsKey(uuid);
    }

    public void clearSnapshot(UUID uuid) {
        inventorySnapshot.remove(uuid);
        armorSnapshot.remove(uuid);
        offHandSnapshot.remove(uuid);
    }

    private ItemStack[] copyContents(ItemStack[] source) {
        if (source == null) return new ItemStack[0];
        ItemStack[] copy = new ItemStack[source.length];
        for (int i = 0; i < source.length; i++) {
            copy[i] = source[i] != null ? source[i].clone() : null;
        }
        return copy;
    }
}
