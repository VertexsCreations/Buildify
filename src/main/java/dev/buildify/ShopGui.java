package dev.buildify;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

import java.util.ArrayList;
import java.util.List;

public final class ShopGui extends BaseGui {
    private static final int PER_PAGE = 45;

    private final BuildifyPlugin plugin;
    private final List<Listing> list;
    private final int page;
    private final String category;

    /** category = null shows every build. */
    public ShopGui(BuildifyPlugin plugin, int page, String category) {
        this.plugin = plugin;
        this.category = category;
        List<Listing> all = plugin.shop().all();
        if (category == null) {
            this.list = all;
        } else {
            this.list = all.stream().filter(l -> l.category().equals(category)).toList();
        }
        this.page = Math.max(0, page);
        String title = category == null ? "Buildify Shop: all builds" : "Buildify Shop: " + Categories.display(category);
        this.inv = Bukkit.createInventory(this, 54, Component.text(title));
        render();
    }

    private void render() {
        for (int i = 0; i < PER_PAGE; i++) {
            int idx = page * PER_PAGE + i;
            if (idx >= list.size()) break;
            Listing l = list.get(idx);
            List<Component> lore = new ArrayList<>();
            lore.add(Msg.item("Seller: " + l.sellerName(), NamedTextColor.GRAY));
            lore.add(Msg.item("Category: " + Categories.display(l.category()), NamedTextColor.GRAY));
            lore.add(Msg.item("Size: " + l.sx() + " x " + l.sy() + " x " + l.sz(), NamedTextColor.GRAY));
            lore.add(Msg.item("Price: " + plugin.money(l.price()), NamedTextColor.GOLD));
            List<String> farm = RateManager.describe(l.rates(), 3);
            if (!farm.isEmpty()) {
                lore.add(Msg.item("Produces (seller-tested):", NamedTextColor.GREEN));
                for (String f : farm) lore.add(Msg.item(" " + f, NamedTextColor.DARK_GREEN));
            }
            lore.add(Msg.item("Click to view", NamedTextColor.YELLOW));
            inv.setItem(i, Items.make(l.icon(), Msg.item(l.name(), NamedTextColor.WHITE), lore));
        }
        if (list.isEmpty()) {
            inv.setItem(22, Items.make(Material.BARRIER, Msg.item("No builds here yet", NamedTextColor.RED),
                    List.of(Msg.item("Use /buildify tool then /buildify sell", NamedTextColor.GRAY))));
        }
        for (int i = 45; i < 54; i++) inv.setItem(i, Items.filler());
        if (page > 0) inv.setItem(45, Items.make(Material.ARROW, Msg.item("Previous page", NamedTextColor.YELLOW), null));
        if ((page + 1) * PER_PAGE < list.size()) {
            inv.setItem(53, Items.make(Material.ARROW, Msg.item("Next page", NamedTextColor.YELLOW), null));
        }
        inv.setItem(47, Items.make(Material.COMPASS, Msg.item("Categories", NamedTextColor.AQUA), null));
        inv.setItem(49, Items.make(Material.BARRIER, Msg.item("Close", NamedTextColor.RED), null));
    }

    @Override
    public void click(Player p, InventoryClickEvent e) {
        int slot = e.getSlot();
        if (slot < PER_PAGE) {
            int idx = page * PER_PAGE + slot;
            if (idx < list.size()) new ListingGui(plugin, list.get(idx), p).open(p);
        } else if (slot == 45 && page > 0) {
            new ShopGui(plugin, page - 1, category).open(p);
        } else if (slot == 53 && (page + 1) * PER_PAGE < list.size()) {
            new ShopGui(plugin, page + 1, category).open(p);
        } else if (slot == 47) {
            new CategoryGui(plugin).open(p);
        } else if (slot == 49) {
            p.closeInventory();
        }
    }
}
