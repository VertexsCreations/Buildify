package dev.buildify;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Detail screen: Cancel, Buy and (optional) Preview. */
public final class ListingGui extends BaseGui {
    private static final int CANCEL = 11, BUY = 13, PREVIEW = 14, REMOVE = 22;

    private final BuildifyPlugin plugin;
    private final Listing listing;
    private final boolean canRemove;

    public ListingGui(BuildifyPlugin plugin, Listing listing, Player viewer) {
        this.plugin = plugin;
        this.listing = listing;
        this.canRemove = (viewer.getUniqueId().equals(listing.seller()) && viewer.hasPermission("buildify.edit.own"))
                || viewer.hasPermission("buildify.admin.remove");
        this.inv = Bukkit.createInventory(this, 27, Component.text(listing.name()));

        List<Component> lore = new ArrayList<>();
        lore.add(Msg.item("Seller: " + listing.sellerName(), NamedTextColor.GRAY));
        lore.add(Msg.item("Category: " + Categories.display(listing.category()), NamedTextColor.GRAY));
        if (canRemove) lore.add(Msg.item("ID: " + listing.id(), NamedTextColor.DARK_GRAY));
        lore.add(Msg.item("Size: " + listing.sx() + " x " + listing.sy() + " x " + listing.sz(), NamedTextColor.GRAY));
        lore.add(Msg.item("Price: " + plugin.money(listing.price()), NamedTextColor.GOLD));
        List<String> farm = RateManager.describe(listing.rates(), 6);
        if (!farm.isEmpty()) {
            lore.add(Msg.item("Produces (seller-tested):", NamedTextColor.GREEN));
            for (String f : farm) lore.add(Msg.item(" " + f, NamedTextColor.DARK_GREEN));
        }
        Build build = plugin.storage().load(listing.id());
        if (build != null) {
            Map<Material, Integer> mats = build.materials();
            lore.add(Msg.item("Materials: " + mats.size() + " types, " + build.totalItems() + " items",
                    NamedTextColor.AQUA));
            int shown = 0;
            for (Map.Entry<Material, Integer> e : mats.entrySet()) {
                if (shown++ >= 6) {
                    lore.add(Msg.item("...", NamedTextColor.DARK_GRAY));
                    break;
                }
                lore.add(Msg.item(" " + e.getValue() + "x " + Msg.pretty(e.getKey()), NamedTextColor.DARK_AQUA));
            }
        }
        inv.setItem(4, Items.make(listing.icon(), Msg.item(listing.name(), NamedTextColor.WHITE), lore));
        inv.setItem(CANCEL, Items.make(Material.RED_CONCRETE, Msg.item("Cancel", NamedTextColor.RED), null));
        inv.setItem(BUY, Items.make(Material.LIME_CONCRETE, Msg.item("Buy", NamedTextColor.GREEN),
                List.of(Msg.item("Price: " + plugin.money(listing.price()), NamedTextColor.GOLD),
                        Msg.item("You get a one-use blueprint", NamedTextColor.GRAY))));
        inv.setItem(PREVIEW, Items.make(Material.ENDER_EYE, Msg.item("Preview", NamedTextColor.AQUA),
                List.of(Msg.item("Optional: see the build before buying", NamedTextColor.GRAY))));
        if (canRemove) {
            inv.setItem(REMOVE, Items.make(Material.BARRIER, Msg.item("Remove listing", NamedTextColor.DARK_RED), null));
        }
        for (int i = 0; i < 27; i++) {
            if (inv.getItem(i) == null) inv.setItem(i, Items.filler());
        }
    }

    @Override
    public void click(Player p, InventoryClickEvent e) {
        switch (e.getSlot()) {
            case CANCEL -> p.closeInventory();
            case BUY -> Bukkit.getScheduler().runTask(plugin, () -> {
                p.closeInventory();
                plugin.shop().purchase(p, listing);
            });
            case PREVIEW -> Bukkit.getScheduler().runTask(plugin, () -> {
                p.closeInventory();
                plugin.previews().start(p, listing);
            });
            case REMOVE -> {
                if (!canRemove) return;
                plugin.shop().remove(listing.id());
                p.closeInventory();
                Msg.ok(p, "Listing removed. Blueprints already sold still work.");
            }
            default -> { }
        }
    }
}
