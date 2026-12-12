package dev.buildify;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.Container;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Measures how many items a farm delivers into a container (hoppers, droppers, item pickups),
 * and turns that into items per hour.
 */
public final class RateManager {
    private static final class Measure {
        UUID world;
        int x, y, z;
        long start;
        final Map<Material, Integer> counts = new EnumMap<>(Material.class);
        BukkitTask task;
    }

    private final BuildifyPlugin plugin;
    private final Map<UUID, Measure> active = new HashMap<>();
    private final Map<UUID, Map<Material, Integer>> last = new HashMap<>();

    public RateManager(BuildifyPlugin plugin) {
        this.plugin = plugin;
    }

    public void start(Player p) {
        if (!p.hasPermission("buildify.measure")) {
            Msg.error(p, "You can't measure farms.");
            return;
        }
        if (active.containsKey(p.getUniqueId())) {
            Msg.error(p, "A measurement is already running. Use /buildify measure stop or cancel.");
            return;
        }
        Block b = p.getTargetBlockExact(6);
        if (b == null || !(b.getState() instanceof Container container)) {
            Msg.error(p, "Look at the chest, barrel or hopper where the farm's items end up, then try again.");
            return;
        }
        Location l = container.getInventory().getLocation();
        if (l == null || l.getWorld() == null) l = b.getLocation();

        Measure m = new Measure();
        m.world = l.getWorld().getUID();
        m.x = l.getBlockX();
        m.y = l.getBlockY();
        m.z = l.getBlockZ();
        m.start = System.currentTimeMillis();
        int minutes = Math.max(1, plugin.getConfig().getInt("measure.minutes", 10));
        UUID id = p.getUniqueId();
        m.task = Bukkit.getScheduler().runTaskLater(plugin, () -> finish(id), minutes * 60L * 20L);
        active.put(id, m);
        Msg.ok(p, "Measuring for " + minutes + " minutes. Stay near the farm so it stays loaded, and don't "
                + "put items in the container yourself. /buildify measure stop ends it early (min 1 minute).");
    }

    public void stop(Player p) {
        Measure m = active.get(p.getUniqueId());
        if (m == null) {
            Msg.error(p, "No measurement is running.");
            return;
        }
        long seconds = (System.currentTimeMillis() - m.start) / 1000;
        if (seconds < 60) {
            Msg.error(p, "Measure for at least 1 minute (" + seconds + "s so far).");
            return;
        }
        finish(p.getUniqueId());
    }

    public void cancel(Player p) {
        Measure m = active.remove(p.getUniqueId());
        if (m == null) {
            Msg.error(p, "No measurement is running.");
            return;
        }
        if (m.task != null) m.task.cancel();
        Msg.info(p, "Measurement cancelled.");
    }

    public void clear(Player p) {
        last.remove(p.getUniqueId());
        Msg.info(p, "Saved farm rates discarded.");
    }

    public void onQuit(UUID id) {
        Measure m = active.remove(id);
        if (m != null && m.task != null) m.task.cancel();
    }

    public void cancelAll() {
        for (Measure m : active.values()) {
            if (m.task != null) m.task.cancel();
        }
        active.clear();
    }

    private void finish(UUID id) {
        Measure m = active.remove(id);
        if (m == null) return;
        if (m.task != null) m.task.cancel();
        Player p = Bukkit.getPlayer(id);
        double seconds = Math.max(1, (System.currentTimeMillis() - m.start) / 1000.0);

        Map<Material, Integer> rates = new EnumMap<>(Material.class);
        for (Map.Entry<Material, Integer> e : m.counts.entrySet()) {
            long perHour = Math.round(e.getValue() * 3600.0 / seconds);
            if (perHour > 0) rates.put(e.getKey(), (int) Math.min(perHour, Integer.MAX_VALUE));
        }
        if (rates.isEmpty()) {
            if (p != null) Msg.error(p, "No items arrived during the measurement. Nothing was saved.");
            return;
        }
        last.put(id, rates);
        if (p != null) {
            Msg.ok(p, "Measured over " + Math.round(seconds / 60.0) + " min:");
            for (String line : describe(rates, 8)) Msg.info(p, " " + line);
            Msg.info(p, "These rates are attached to your next /buildify sell. "
                    + "(/buildify measure clear to discard)");
        }
    }

    /** Called for every item that enters an inventory (hopper moves, item pickups). */
    public void record(Inventory inv, ItemStack stack) {
        if (active.isEmpty() || stack == null || stack.getType().isAir()) return;
        Location l = inv.getLocation();
        if (l == null || l.getWorld() == null) return;
        UUID world = l.getWorld().getUID();
        for (Measure m : active.values()) {
            if (m.world.equals(world) && m.x == l.getBlockX() && m.y == l.getBlockY() && m.z == l.getBlockZ()) {
                m.counts.merge(stack.getType(), stack.getAmount(), Integer::sum);
            }
        }
    }

    /** Takes the last measured rates (and forgets them). Never null. */
    public Map<Material, Integer> take(UUID id) {
        Map<Material, Integer> r = last.remove(id);
        return r == null ? Map.of() : r;
    }

    /** Lines like "Iron Ingot: 1,800/h", highest first. */
    public static List<String> describe(Map<Material, Integer> rates, int max) {
        List<Map.Entry<Material, Integer>> entries = new ArrayList<>(rates.entrySet());
        entries.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        List<String> out = new ArrayList<>();
        for (Map.Entry<Material, Integer> e : entries) {
            if (out.size() >= max) break;
            out.add(Msg.pretty(e.getKey()) + ": " + String.format(Locale.US, "%,d", e.getValue()) + "/h");
        }
        return out;
    }
}
