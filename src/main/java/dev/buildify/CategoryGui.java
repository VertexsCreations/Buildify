package dev.buildify;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

import java.util.List;

/** First screen of the shop: pick a category (or all builds). */
public final class CategoryGui extends BaseGui {
    private static final int ALL_SLOT = 40;
    private static final int CLOSE_SLOT = 44;
    private static final int MAX_CATEGORIES = 21;

    private final BuildifyPlugin plugin;
    private final List<String> keys;

    public CategoryGui(BuildifyPlugin plugin) {
        this.plugin = plugin;
        this.keys = Categories.keys(plugin);
        this.inv = Bukkit.createInventory(this, 45, Component.text("Buildify Shop"));

        List<Listing> all = plugin.shop().all();
        for (int i = 0; i < keys.size() && i < MAX_CATEGORIES; i++) {
            String k = keys.get(i);
            long count = all.stream().filter(l -> l.category().equals(k)).count();
            inv.setItem(slotOf(i), Items.make(Categories.icon(plugin, k),
                    Msg.item(Categories.display(k), NamedTextColor.WHITE),
                    List.of(Msg.item(count + (count == 1 ? " build" : " builds"), NamedTextColor.GRAY),
                            Msg.item("Click to browse", NamedTextColor.YELLOW))));
        }
        inv.setItem(ALL_SLOT, Items.make(Material.NETHER_STAR, Msg.item("All builds", NamedTextColor.GOLD),
                List.of(Msg.item(all.size() + " in total", NamedTextColor.GRAY))));
        inv.setItem(CLOSE_SLOT, Items.make(Material.BARRIER, Msg.item("Close", NamedTextColor.RED), null));
        for (int i = 0; i < 45; i++) {
            if (inv.getItem(i) == null) inv.setItem(i, Items.filler());
        }
    }

    private static int slotOf(int index) {
        return 10 + (index / 7) * 9 + (index % 7);
    }

    @Override
    public void click(Player p, InventoryClickEvent e) {
        int slot = e.getSlot();
        if (slot == ALL_SLOT) {
            new ShopGui(plugin, 0, null).open(p);
        } else if (slot == CLOSE_SLOT) {
            p.closeInventory();
        } else if (slot >= 10) {
            int row = (slot - 10) / 9;
            int col = (slot - 10) % 9;
            if (col >= 7) return;
            int idx = row * 7 + col;
            if (idx < keys.size() && idx < MAX_CATEGORIES) new ShopGui(plugin, 0, keys.get(idx)).open(p);
        }
    }
}
