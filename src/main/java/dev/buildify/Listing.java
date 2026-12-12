package dev.buildify;

import org.bukkit.Material;

import java.util.Map;
import java.util.UUID;

/** rates = items per hour the build's farm produces (seller-tested), may be empty. */
public record Listing(String id, String name, UUID seller, String sellerName, double price,
                      int sx, int sy, int sz, long created, Map<Material, Integer> rates) {
    public Listing {
        rates = rates == null ? Map.of() : Map.copyOf(rates);
    }
}
