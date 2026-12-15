package dev.buildify;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Create-mod style outlines: glowing bars (block displays) along the edges of a box,
 * an optional translucent fill and a size label. Each outline is only visible to one player.
 */
public final class OutlineManager implements Listener {
    public enum Tint {
        GREEN(Material.LIME_CONCRETE, Material.LIME_STAINED_GLASS, NamedTextColor.GREEN),
        RED(Material.RED_CONCRETE, Material.RED_STAINED_GLASS, NamedTextColor.RED),
        BLUE(Material.LIGHT_BLUE_CONCRETE, Material.LIGHT_BLUE_STAINED_GLASS, NamedTextColor.AQUA),
        YELLOW(Material.YELLOW_CONCRETE, Material.YELLOW_STAINED_GLASS, NamedTextColor.YELLOW);

        final BlockData edge;
        final BlockData fill;
        final NamedTextColor text;

        Tint(Material edge, Material fill, NamedTextColor text) {
            this.edge = edge.createBlockData();
            this.fill = fill.createBlockData();
            this.text = text;
        }
    }

    private static final class Outline {
        World world;
        final List<BlockDisplay> edges = new ArrayList<>();
        BlockDisplay fill;
        TextDisplay label;
        Tint tint;
        String key = "";

        boolean valid() {
            for (BlockDisplay d : edges) {
                if (!d.isValid()) return false;
            }
            return true;
        }
    }

    private final BuildifyPlugin plugin;
    private final Map<UUID, Map<String, Outline>> outlines = new HashMap<>();

    public OutlineManager(BuildifyPlugin plugin) {
        this.plugin = plugin;
    }

    /** Shows (or moves) a box from (x1,y1,z1) to (x2,y2,z2) for one player. labelText may be null. */
    public void show(Player p, String channel, World world, double x1, double y1, double z1,
                     double x2, double y2, double z2, Tint tint, String labelText) {
        Map<String, Outline> mine = outlines.computeIfAbsent(p.getUniqueId(), k -> new HashMap<>());
        Outline o = mine.get(channel);
        String key = world.getUID() + ":" + x1 + ":" + y1 + ":" + z1 + ":" + x2 + ":" + y2 + ":" + z2
                + ":" + tint + ":" + labelText;

        if (o != null && (!o.world.equals(world) || !o.valid())) {
            remove(o);
            mine.remove(channel);
            o = null;
        }
        if (o != null && key.equals(o.key)) return;
        if (o == null) {
            o = create(p, world, x1, y1, z1);
            mine.put(channel, o);
        }
        layout(p, o, x1, y1, z1, x2, y2, z2, tint, labelText);
        o.key = key;
    }

    public void hide(Player p, String channel) {
        Map<String, Outline> mine = outlines.get(p.getUniqueId());
        if (mine == null) return;
        Outline o = mine.remove(channel);
        if (o != null) remove(o);
        if (mine.isEmpty()) outlines.remove(p.getUniqueId());
    }

    public void hideAll(UUID id) {
        Map<String, Outline> mine = outlines.remove(id);
        if (mine == null) return;
        for (Outline o : mine.values()) remove(o);
    }

    public void removeAll() {
        for (Map<String, Outline> mine : outlines.values()) {
            for (Outline o : mine.values()) remove(o);
        }
        outlines.clear();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        hideAll(e.getPlayer().getUniqueId());
    }

    // ---------------------------------------------------------------- internals

    private Outline create(Player p, World world, double x, double y, double z) {
        Outline o = new Outline();
        o.world = world;
        Location start = new Location(world, x, y, z);
        for (int i = 0; i < 12; i++) {
            o.edges.add(spawnBlock(p, world, start, Tint.GREEN.edge));
        }
        if (plugin.getConfig().getBoolean("outline.fill", true)) {
            o.fill = spawnBlock(p, world, start, Tint.GREEN.fill);
        }
        o.tint = Tint.GREEN;
        return o;
    }

    private BlockDisplay spawnBlock(Player viewer, World world, Location loc, BlockData data) {
        BlockDisplay d = world.spawn(loc, BlockDisplay.class, e -> {
            e.setBlock(data);
            e.setBrightness(new Display.Brightness(15, 15));
            e.setVisibleByDefault(false);
            e.setPersistent(false);
        });
        viewer.showEntity(plugin, d);
        return d;
    }

    private void layout(Player p, Outline o, double x1, double y1, double z1,
                        double x2, double y2, double z2, Tint tint, String labelText) {
        World w = o.world;
        float t = (float) plugin.getConfig().getDouble("outline.thickness", 0.07);
        float dx = (float) (x2 - x1), dy = (float) (y2 - y1), dz = (float) (z2 - z1);
        double h = t / 2.0;

        if (o.tint != tint) {
            for (BlockDisplay d : o.edges) d.setBlock(tint.edge);
            if (o.fill != null) o.fill.setBlock(tint.fill);
            o.tint = tint;
        }

        int i = 0;
        // four edges along X
        for (int yi = 0; yi < 2; yi++) {
            for (int zi = 0; zi < 2; zi++) {
                place(o.edges.get(i++), w, x1 - h, (yi == 0 ? y1 : y2) - h, (zi == 0 ? z1 : z2) - h,
                        dx + t, t, t);
            }
        }
        // four edges along Y
        for (int xi = 0; xi < 2; xi++) {
            for (int zi = 0; zi < 2; zi++) {
                place(o.edges.get(i++), w, (xi == 0 ? x1 : x2) - h, y1 - h, (zi == 0 ? z1 : z2) - h,
                        t, dy + t, t);
            }
        }
        // four edges along Z
        for (int xi = 0; xi < 2; xi++) {
            for (int yi = 0; yi < 2; yi++) {
                place(o.edges.get(i++), w, (xi == 0 ? x1 : x2) - h, (yi == 0 ? y1 : y2) - h, z1 - h,
                        t, t, dz + t);
            }
        }
        if (o.fill != null) {
            double e = 0.015;
            place(o.fill, w, x1 - e, y1 - e, z1 - e, dx + 2 * (float) e, dy + 2 * (float) e, dz + 2 * (float) e);
        }

        if (labelText == null) {
            if (o.label != null) {
                o.label.remove();
                o.label = null;
            }
        } else {
            Location ll = new Location(w, (x1 + x2) / 2.0, y2 + 0.7, (z1 + z2) / 2.0);
            Component text = Component.text(labelText, tint.text);
            if (o.label == null || !o.label.isValid()) {
                o.label = w.spawn(ll, TextDisplay.class, td -> {
                    td.text(text);
                    td.setBillboard(Display.Billboard.CENTER);
                    td.setBrightness(new Display.Brightness(15, 15));
                    td.setVisibleByDefault(false);
                    td.setPersistent(false);
                });
                p.showEntity(plugin, o.label);
            } else {
                o.label.teleport(ll);
                o.label.text(text);
            }
        }
    }

    private static void place(BlockDisplay d, World w, double lx, double ly, double lz,
                              float sx, float sy, float sz) {
        d.teleport(new Location(w, lx, ly, lz));
        d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(),
                new Vector3f(sx, sy, sz), new AxisAngle4f()));
    }

    private static void remove(Outline o) {
        for (BlockDisplay d : o.edges) d.remove();
        if (o.fill != null) o.fill.remove();
        if (o.label != null) o.label.remove();
    }
}
