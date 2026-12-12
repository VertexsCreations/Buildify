package dev.buildify;

import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;

public final class Items {
    private Items() {}

    public static ItemStack make(Material material, Component name, List<Component> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(name);
        if (lore != null && !lore.isEmpty()) meta.lore(lore);
        item.setItemMeta(meta);
        return item;
    }

    public static ItemStack filler() {
        return make(Material.GRAY_STAINED_GLASS_PANE, Component.text(" "), null);
    }
}
