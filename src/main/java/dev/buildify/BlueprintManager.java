package dev.buildify;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

/** Blueprint records (server side) and the paper items that point to them. */
public final class BlueprintManager {
    private final BuildifyPlugin plugin;
    private final NamespacedKey key;
    private final File file;
    private final Map<UUID, Blueprint> blueprints = new HashMap<>();
    private boolean dirty;

    public BlueprintManager(BuildifyPlugin plugin) {
        this.plugin = plugin;
        this.key = plugin.key("blueprint");
        this.file = new File(plugin.getDataFolder(), "blueprints.yml");
        load();
    }

    private void load() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = y.getConfigurationSection("blueprints");
        if (root == null) return;
        for (String k : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(k);
            if (s == null) continue;
            try {
                List<Integer> size = s.getIntegerList("size");
                Blueprint bp = new Blueprint(UUID.fromString(k), s.getString("build", ""),
                        s.getString("name", "Build"), UUID.fromString(s.getString("owner", "")),
                        size.get(0), size.get(1), size.get(2));
                ConfigurationSection dep = s.getConfigurationSection("deposits");
                if (dep != null) {
                    for (String m : dep.getKeys(false)) {
                        Material mat = Material.matchMaterial(m);
                        if (mat != null && dep.getInt(m) > 0) bp.deposits.put(mat, dep.getInt(m));
                    }
                }
                blueprints.put(bp.id, bp);
            } catch (Exception ex) {
                plugin.getLogger().warning("Skipping broken blueprint " + k);
            }
        }
    }

    public void startTask() {
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (dirty) saveNow();
        }, 200L, 200L);
    }

    public void markDirty() {
        dirty = true;
    }

    public void saveNow() {
        dirty = false;
        YamlConfiguration y = new YamlConfiguration();
        for (Blueprint bp : blueprints.values()) {
            String p = "blueprints." + bp.id + ".";
            y.set(p + "build", bp.buildId);
            y.set(p + "name", bp.name);
            y.set(p + "owner", bp.owner.toString());
            y.set(p + "size", List.of(bp.sx, bp.sy, bp.sz));
            for (Map.Entry<Material, Integer> e : bp.deposits.entrySet()) {
                y.set(p + "deposits." + e.getKey().name(), e.getValue());
            }
        }
        try {
            y.save(file);
        } catch (IOException ex) {
            plugin.getLogger().log(Level.WARNING, "Could not save blueprints.yml", ex);
        }
    }

    public Blueprint create(Listing l, UUID owner) {
        Blueprint bp = new Blueprint(UUID.randomUUID(), l.id(), l.name(), owner, l.sx(), l.sy(), l.sz());
        blueprints.put(bp.id, bp);
        saveNow();
        return bp;
    }

    public Blueprint get(UUID id) {
        return blueprints.get(id);
    }

    public void delete(UUID id) {
        blueprints.remove(id);
        saveNow();
    }

    public ItemStack item(Blueprint bp) {
        ItemStack it = new ItemStack(Material.PAPER);
        ItemMeta m = it.getItemMeta();
        m.displayName(Msg.item("Blueprint: " + bp.name, NamedTextColor.AQUA));
        m.lore(List.of(
                Msg.item("Size: " + bp.sx + " x " + bp.sy + " x " + bp.sz, NamedTextColor.GRAY),
                Msg.item("Hold it: shows where the build will go", NamedTextColor.GRAY),
                Msg.item("Shift + right click: materials", NamedTextColor.GRAY),
                Msg.item("Right click: build (all materials + free space)", NamedTextColor.GRAY),
                Msg.item("One use only", NamedTextColor.YELLOW)));
        m.setEnchantmentGlintOverride(true);
        m.getPersistentDataContainer().set(key, PersistentDataType.STRING, bp.id.toString());
        it.setItemMeta(m);
        return it;
    }

    /** True for any item carrying a blueprint tag, even if its record is gone. */
    public boolean isBlueprintItem(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(key, PersistentDataType.STRING);
    }

    /** The record behind an item, or null. */
    public Blueprint fromItem(ItemStack item) {
        if (!isBlueprintItem(item)) return null;
        String raw = item.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING);
        try {
            return raw == null ? null : blueprints.get(UUID.fromString(raw));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    public static boolean isComplete(Build build, Blueprint bp) {
        for (Map.Entry<Material, Integer> e : build.materials().entrySet()) {
            if (bp.deposits.getOrDefault(e.getKey(), 0) < e.getValue()) return false;
        }
        return true;
    }
}
