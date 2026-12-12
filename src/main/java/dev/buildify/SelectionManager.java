package dev.buildify;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Holds each player's selection and the wand item. */
public final class SelectionManager {
    public static final class Selection {
        public UUID worldId;
        public int x1, y1, z1, x2, y2, z2;
        public boolean has1, has2;

        public boolean complete() {
            return has1 && has2;
        }

        public void reset() {
            worldId = null;
            has1 = false;
            has2 = false;
        }

        public int minX() { return Math.min(x1, x2); }
        public int minY() { return Math.min(y1, y2); }
        public int minZ() { return Math.min(z1, z2); }
        public int maxX() { return Math.max(x1, x2); }
        public int maxY() { return Math.max(y1, y2); }
        public int maxZ() { return Math.max(z1, z2); }
    }

    private final BuildifyPlugin plugin;
    private final NamespacedKey wandKey;
    private final Map<UUID, Selection> selections = new HashMap<>();

    public SelectionManager(BuildifyPlugin plugin) {
        this.plugin = plugin;
        this.wandKey = plugin.key("wand");
    }

    public ItemStack createWand() {
        ItemStack item = new ItemStack(Material.BLAZE_ROD);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Msg.item("Buildify Wand", NamedTextColor.GOLD));
        meta.lore(List.of(
                Msg.item("Left click a block: corner 1", NamedTextColor.GRAY),
                Msg.item("Right click a block: corner 2", NamedTextColor.GRAY),
                Msg.item("Breaks after the selection is done", NamedTextColor.DARK_GRAY)));
        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(wandKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    public boolean isWand(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(wandKey, PersistentDataType.BYTE);
    }

    public Selection get(UUID id) {
        return selections.get(id);
    }

    public Selection getOrCreate(UUID id) {
        return selections.computeIfAbsent(id, k -> new Selection());
    }

    public void clear(UUID id) {
        selections.remove(id);
    }

    public void startTask() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 10L);
    }

    private void tick() {
        for (Map.Entry<UUID, Selection> e : selections.entrySet()) {
            Player p = Bukkit.getPlayer(e.getKey());
            Selection s = e.getValue();
            if (p == null || s.worldId == null || !p.getWorld().getUID().equals(s.worldId)) continue;
            if (s.complete()) {
                ParticleBox.draw(p, s.minX(), s.minY(), s.minZ(), s.maxX() + 1, s.maxY() + 1, s.maxZ() + 1,
                        Color.AQUA);
            } else if (s.has1) {
                ParticleBox.draw(p, s.x1, s.y1, s.z1, s.x1 + 1, s.y1 + 1, s.z1 + 1, Color.YELLOW);
            } else if (s.has2) {
                ParticleBox.draw(p, s.x2, s.y2, s.z2, s.x2 + 1, s.y2 + 1, s.z2 + 1, Color.YELLOW);
            }
        }
    }
}
