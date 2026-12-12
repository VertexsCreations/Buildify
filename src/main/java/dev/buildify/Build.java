package dev.buildify;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Bed;
import org.bukkit.block.data.type.Candle;
import org.bukkit.block.data.type.Door;
import org.bukkit.block.data.type.SeaPickle;
import org.bukkit.block.data.type.Slab;
import org.bukkit.block.data.type.Snow;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.block.data.type.TrapDoor;
import org.bukkit.block.data.type.TurtleEgg;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A saved build: palette of block states + one palette index per block. */
public final class Build {
    public record SignText(int x, int y, int z, String[] front, String[] back) {}

    public final int sx, sy, sz;
    public final String[] palette;
    /** Palette index per block, index = (y * sz + z) * sx + x */
    public final int[] blocks;
    public final List<SignText> signs;

    private final BlockData[] parsed;
    private Map<Material, Integer> materials;

    public Build(int sx, int sy, int sz, String[] palette, int[] blocks, List<SignText> signs) {
        this.sx = sx;
        this.sy = sy;
        this.sz = sz;
        this.palette = palette;
        this.blocks = blocks;
        this.signs = signs;
        this.parsed = new BlockData[palette.length];
    }

    public int index(int x, int y, int z) {
        return (y * sz + z) * sx + x;
    }

    public BlockData data(int paletteIndex) {
        BlockData d = parsed[paletteIndex];
        if (d == null) {
            try {
                d = Bukkit.createBlockData(palette[paletteIndex]);
            } catch (IllegalArgumentException ex) {
                d = Bukkit.createBlockData(Material.AIR);
            }
            parsed[paletteIndex] = d;
        }
        return d;
    }

    /** Items needed to place this build, most needed first. */
    public synchronized Map<Material, Integer> materials() {
        if (materials != null) return materials;
        int[] counts = new int[palette.length];
        for (int b : blocks) counts[b]++;

        Map<Material, Integer> raw = new HashMap<>();
        for (int i = 0; i < counts.length; i++) {
            if (counts[i] == 0) continue;
            BlockData bd = data(i);
            int per = itemsPer(bd);
            if (per <= 0) continue;
            Material m = bd.getPlacementMaterial();
            if (m.isAir() || !m.isItem()) continue;
            raw.merge(m, per * counts[i], Integer::sum);
        }

        List<Map.Entry<Material, Integer>> entries = new ArrayList<>(raw.entrySet());
        entries.sort((a, b) -> {
            int c = Integer.compare(b.getValue(), a.getValue());
            return c != 0 ? c : a.getKey().name().compareTo(b.getKey().name());
        });
        Map<Material, Integer> sorted = new LinkedHashMap<>();
        for (Map.Entry<Material, Integer> e : entries) sorted.put(e.getKey(), e.getValue());
        materials = Collections.unmodifiableMap(sorted);
        return materials;
    }

    public int totalItems() {
        int total = 0;
        for (int v : materials().values()) total += v;
        return total;
    }

    /** How many items one block of this state costs (0 = free / not an item). */
    private static int itemsPer(BlockData bd) {
        if (bd.getMaterial().isAir()) return 0;
        if (bd instanceof Door d && d.getHalf() == Bisected.Half.TOP) return 0;
        if (bd instanceof Bed b && b.getPart() == Bed.Part.HEAD) return 0;
        if (bd instanceof Bisected bi && !(bd instanceof Stairs) && !(bd instanceof TrapDoor)
                && bi.getHalf() == Bisected.Half.TOP) return 0;
        if (bd instanceof Slab s && s.getType() == Slab.Type.DOUBLE) return 2;
        if (bd instanceof Snow sn) return sn.getLayers();
        if (bd instanceof Candle c) return c.getCandles();
        if (bd instanceof SeaPickle sp) return sp.getPickles();
        if (bd instanceof TurtleEgg te) return te.getEggs();
        return 1;
    }
}
