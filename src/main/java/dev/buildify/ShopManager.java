package dev.buildify;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

public final class ShopManager {
    private final BuildifyPlugin plugin;
    private final File file;
    private final Map<String, Listing> listings = new LinkedHashMap<>();

    public ShopManager(BuildifyPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "shop.yml");
        load();
    }

    private void load() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = y.getConfigurationSection("listings");
        if (root == null) return;
        for (String id : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(id);
            if (s == null) continue;
            try {
                List<Integer> size = s.getIntegerList("size");
                listings.put(id, new Listing(id, s.getString("name", "Build"),
                        UUID.fromString(s.getString("seller", "")), s.getString("seller-name", "?"),
                        s.getDouble("price"), size.get(0), size.get(1), size.get(2), s.getLong("created"),
                        readRates(s.getConfigurationSection("rates")),
                        Material.matchMaterial(s.getString("icon", "PAPER")), s.getString("category", "other")));
            } catch (Exception ex) {
                plugin.getLogger().warning("Skipping broken listing " + id);
            }
        }
    }

    private static Map<Material, Integer> readRates(ConfigurationSection sec) {
        Map<Material, Integer> out = new EnumMap<>(Material.class);
        if (sec == null) return out;
        for (String k : sec.getKeys(false)) {
            Material m = Material.matchMaterial(k);
            if (m != null && sec.getInt(k) > 0) out.put(m, sec.getInt(k));
        }
        return out;
    }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Listing l : listings.values()) {
            String p = "listings." + l.id() + ".";
            y.set(p + "name", l.name());
            y.set(p + "seller", l.seller().toString());
            y.set(p + "seller-name", l.sellerName());
            y.set(p + "price", l.price());
            y.set(p + "size", List.of(l.sx(), l.sy(), l.sz()));
            y.set(p + "created", l.created());
            y.set(p + "icon", l.icon().name());
            y.set(p + "category", l.category());
            for (Map.Entry<Material, Integer> r : l.rates().entrySet()) {
                y.set(p + "rates." + r.getKey().name(), r.getValue());
            }
        }
        try {
            y.save(file);
        } catch (IOException ex) {
            plugin.getLogger().log(Level.WARNING, "Could not save shop.yml", ex);
        }
    }

    public void add(Listing l) {
        listings.put(l.id(), l);
        save();
    }

    /** Replaces a listing with the same id (after editing its icon or category). */
    public void update(Listing l) {
        listings.put(l.id(), l);
        save();
    }

    public void remove(String id) {
        if (listings.remove(id) != null) save();
    }

    public Listing get(String id) {
        return listings.get(id);
    }

    /** Newest first. */
    public List<Listing> all() {
        List<Listing> list = new ArrayList<>(listings.values());
        list.sort(Comparator.comparingLong(Listing::created).reversed());
        return list;
    }

    /** Buys a listing: pays, gives a one-use blueprint. Returns true on success. */
    public boolean purchase(Player buyer, Listing l) {
        EconomyHook eco = plugin.economy();
        if (eco == null) {
            Msg.error(buyer, "No economy found. The server needs Vault and an economy plugin.");
            return false;
        }
        if (!buyer.hasPermission("buildify.buy")) {
            Msg.error(buyer, "You can't buy builds.");
            return false;
        }
        if (plugin.getConfig().getBoolean("shop.unlimited-sales", true) == false && get(l.id()) == null) {
            Msg.error(buyer, "This build was already sold.");
            return false;
        }
        if (plugin.storage().load(l.id()) == null) {
            Msg.error(buyer, "This build's data is missing. Tell an admin.");
            return false;
        }
        if (!eco.has(buyer, l.price())) {
            Msg.error(buyer, "You need " + plugin.money(l.price()) + " to buy this.");
            return false;
        }
        if (!eco.withdraw(buyer, l.price())) {
            Msg.error(buyer, "Payment failed.");
            return false;
        }

        double tax = plugin.getConfig().getDouble("shop.tax-percent", 0);
        double payout = l.price() * (1 - tax / 100.0);
        OfflinePlayer seller = Bukkit.getOfflinePlayer(l.seller());
        eco.deposit(seller, payout);

        Blueprint bp = plugin.blueprints().create(l, buyer.getUniqueId());
        ItemStack item = plugin.blueprints().item(bp);
        Map<Integer, ItemStack> left = buyer.getInventory().addItem(item);
        for (ItemStack extra : left.values()) {
            buyer.getWorld().dropItemNaturally(buyer.getLocation(), extra);
        }
        Msg.ok(buyer, "Bought \"" + l.name() + "\" for " + plugin.money(l.price())
                + ". Hold the blueprint to see where it will go. Shift + right click for materials.");

        Player sellerOnline = Bukkit.getPlayer(l.seller());
        if (sellerOnline != null && !sellerOnline.equals(buyer)) {
            Msg.info(sellerOnline, buyer.getName() + " bought your build \"" + l.name()
                    + "\" (+" + plugin.money(payout) + ")");
        }
        if (!plugin.getConfig().getBoolean("shop.unlimited-sales", true)) remove(l.id());
        return true;
    }
}
