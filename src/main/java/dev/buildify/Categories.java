package dev.buildify;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Shop categories, read from config.yml (with built-in defaults if the section is missing). */
public final class Categories {
    private static final Map<String, Material> DEFAULTS = new LinkedHashMap<>();

    static {
        DEFAULTS.put("farms", Material.WHEAT);
        DEFAULTS.put("houses", Material.OAK_DOOR);
        DEFAULTS.put("castles", Material.STONE_BRICKS);
        DEFAULTS.put("redstone", Material.REDSTONE);
        DEFAULTS.put("decoration", Material.FLOWER_POT);
        DEFAULTS.put("other", Material.CHEST);
    }

    private Categories() {}

    public static List<String> keys(BuildifyPlugin plugin) {
        List<String> out = new ArrayList<>();
        ConfigurationSection s = plugin.getConfig().getConfigurationSection("categories");
        if (s != null) {
            for (String k : s.getKeys(false)) out.add(k.toLowerCase(Locale.ROOT));
        }
        if (out.isEmpty()) out.addAll(DEFAULTS.keySet());
        return out;
    }

    /** The configured key matching the input (case-insensitive), or null. */
    public static String match(BuildifyPlugin plugin, String input) {
        for (String k : keys(plugin)) {
            if (k.equalsIgnoreCase(input)) return k;
        }
        return null;
    }

    public static Material icon(BuildifyPlugin plugin, String key) {
        String name = plugin.getConfig().getString("categories." + key);
        Material m = name == null ? DEFAULTS.get(key) : Material.matchMaterial(name);
        return m == null || !m.isItem() ? Material.CHEST : m;
    }

    public static String display(String key) {
        if (key == null || key.isEmpty()) return "Other";
        return Character.toUpperCase(key.charAt(0)) + key.substring(1);
    }
}
