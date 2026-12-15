package dev.buildify;

import org.bukkit.Material;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * rates = items per hour the build's farm produces (seller-tested), may be empty.
 * icon = the item shown in the shop, category = key from config.yml.
 */
public record Listing(String id, String name, UUID seller, String sellerName, double price,
                      int sx, int sy, int sz, long created, Map<Material, Integer> rates,
                      Material icon, String category) {
    public Listing {
        rates = rates == null ? Map.of() : Map.copyOf(rates);
        if (icon == null || icon.isAir() || !icon.isItem()) icon = Material.PAPER;
        category = (category == null || category.isBlank()) ? "other" : category.toLowerCase(Locale.ROOT);
    }

    public Listing withIcon(Material newIcon) {
        return new Listing(id, name, seller, sellerName, price, sx, sy, sz, created, rates, newIcon, category);
    }

    public Listing withCategory(String newCategory) {
        return new Listing(id, name, seller, sellerName, price, sx, sy, sz, created, rates, icon, newCategory);
    }
}
