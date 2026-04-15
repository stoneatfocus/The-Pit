package MCOasis.thePit.models;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

public class PitKit {

    private final String id;
    private String displayName;
    /** Hex color (e.g. 0xFFFF55) used for the kit name on the armor stand. */
    private int nameColor = 0xFFFF55;
    private List<ItemStack> items;
    private ItemStack helmet;
    private ItemStack chestplate;
    private ItemStack leggings;
    private ItemStack boots;
    private ItemStack offhand;
    // What the display armor stand holds
    private Material standMainHand;
    private Material standOffHand;
    private Material standHelmet;
    private Material standChestplate;
    private Material standLeggings;
    private Material standBoots;

    public PitKit(String id) {
        this.id = id;
        this.items = new ArrayList<>();
    }

    public String getId() { return id; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public int getNameColor() { return nameColor; }
    public void setNameColor(int nameColor) { this.nameColor = nameColor; }

    public List<ItemStack> getItems() { return items; }
    public void setItems(List<ItemStack> items) { this.items = items; }

    public ItemStack getHelmet() { return helmet; }
    public void setHelmet(ItemStack helmet) { this.helmet = helmet; }
    public ItemStack getChestplate() { return chestplate; }
    public void setChestplate(ItemStack chestplate) { this.chestplate = chestplate; }
    public ItemStack getLeggings() { return leggings; }
    public void setLeggings(ItemStack leggings) { this.leggings = leggings; }
    public ItemStack getBoots() { return boots; }
    public void setBoots(ItemStack boots) { this.boots = boots; }
    public ItemStack getOffhand() { return offhand; }
    public void setOffhand(ItemStack offhand) { this.offhand = offhand; }

    public Material getStandMainHand() { return standMainHand; }
    public void setStandMainHand(Material m) { this.standMainHand = m; }
    public Material getStandOffHand() { return standOffHand; }
    public void setStandOffHand(Material m) { this.standOffHand = m; }
    public Material getStandHelmet() { return standHelmet; }
    public void setStandHelmet(Material m) { this.standHelmet = m; }
    public Material getStandChestplate() { return standChestplate; }
    public void setStandChestplate(Material m) { this.standChestplate = m; }
    public Material getStandLeggings() { return standLeggings; }
    public void setStandLeggings(Material m) { this.standLeggings = m; }
    public Material getStandBoots() { return standBoots; }
    public void setStandBoots(Material m) { this.standBoots = m; }

    public void save(ConfigurationSection section) {
        section.set("display-name", displayName);
        section.set("name-color", String.format("#%06X", nameColor & 0xFFFFFF));
        // Armor stand display
        if (standMainHand != null) section.set("stand.main-hand", standMainHand.name());
        if (standOffHand != null) section.set("stand.off-hand", standOffHand.name());
        if (standHelmet != null) section.set("stand.helmet", standHelmet.name());
        if (standChestplate != null) section.set("stand.chestplate", standChestplate.name());
        if (standLeggings != null) section.set("stand.leggings", standLeggings.name());
        if (standBoots != null) section.set("stand.boots", standBoots.name());
        // Items (hotbar)
        List<String> itemList = new ArrayList<>();
        for (ItemStack item : items) {
            if (item != null) {
                itemList.add(item.getType().name() + ":" + item.getAmount());
            } else {
                itemList.add("AIR:0");
            }
        }
        section.set("items", itemList);
        saveArmorPiece(section, "helmet", helmet);
        saveArmorPiece(section, "chestplate", chestplate);
        saveArmorPiece(section, "leggings", leggings);
        saveArmorPiece(section, "boots", boots);
        saveArmorPiece(section, "offhand", offhand);
    }

    private void saveArmorPiece(ConfigurationSection section, String key, ItemStack piece) {
        if (piece != null) section.set(key, piece.getType().name());
    }

    public static PitKit load(String id, ConfigurationSection section) {
        PitKit kit = new PitKit(id);
        kit.displayName = section.getString("display-name", id);
        String colorStr = section.getString("name-color", "#FFFF55");
        try { kit.nameColor = Integer.parseInt(colorStr.replace("#", ""), 16); }
        catch (Exception e) { kit.nameColor = 0xFFFF55; }

        ConfigurationSection stand = section.getConfigurationSection("stand");
        if (stand != null) {
            kit.standMainHand = parseMaterial(stand.getString("main-hand"));
            kit.standOffHand  = parseMaterial(stand.getString("off-hand"));
            kit.standHelmet   = parseMaterial(stand.getString("helmet"));
            kit.standChestplate = parseMaterial(stand.getString("chestplate"));
            kit.standLeggings = parseMaterial(stand.getString("leggings"));
            kit.standBoots    = parseMaterial(stand.getString("boots"));
        }

        List<String> itemList = section.getStringList("items");
        for (String entry : itemList) {
            String[] parts = entry.split(":");
            Material mat = parseMaterial(parts[0]);
            if (mat != null && mat != Material.AIR) {
                int amount = parts.length > 1 ? parseInt(parts[1], 1) : 1;
                kit.items.add(new ItemStack(mat, Math.max(amount, 1)));
            } else {
                kit.items.add(null);
            }
        }
        // Trim trailing nulls
        while (!kit.items.isEmpty() && kit.items.get(kit.items.size() - 1) == null) {
            kit.items.remove(kit.items.size() - 1);
        }

        kit.helmet     = parseItemStack(section.getString("helmet"));
        kit.chestplate = parseItemStack(section.getString("chestplate"));
        kit.leggings   = parseItemStack(section.getString("leggings"));
        kit.boots      = parseItemStack(section.getString("boots"));
        kit.offhand    = parseItemStack(section.getString("offhand"));

        return kit;
    }

    private static Material parseMaterial(String s) {
        if (s == null || s.isEmpty()) return null;
        try { return Material.valueOf(s.toUpperCase()); } catch (Exception e) { return null; }
    }
    private static ItemStack parseItemStack(String s) {
        Material mat = parseMaterial(s);
        return mat != null ? new ItemStack(mat) : null;
    }
    private static int parseInt(String s, int def) {
        try { return Integer.parseInt(s); } catch (Exception e) { return def; }
    }
}
