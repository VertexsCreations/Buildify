package dev.buildify;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Sign;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.sign.Side;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Places blocks layer by layer with a per-tick budget. */
public final class PasteJob extends TickJob {
    public record Op(int x, int y, int z, BlockData data, Build.SignText sign) {}

    /** Redstone parts are placed again with physics at the end so farms start correctly. */
    private static final Set<Material> REFRESH = EnumSet.of(
            Material.REDSTONE_WIRE, Material.REPEATER, Material.COMPARATOR, Material.OBSERVER,
            Material.REDSTONE_TORCH, Material.REDSTONE_WALL_TORCH, Material.PISTON, Material.STICKY_PISTON,
            Material.HOPPER, Material.DROPPER, Material.DISPENSER, Material.REDSTONE_LAMP, Material.TARGET);

    private final World world;
    private final List<Op> ops;
    private final List<Op> refresh = new ArrayList<>();
    private final int perTick;
    private final Runnable done;
    private Player notify;
    private int index;
    private int refreshIndex;
    private int ticks;

    public PasteJob(World world, List<Op> ops, int perTick, boolean refreshRedstone, Runnable done) {
        this.world = world;
        this.ops = ops;
        this.perTick = Math.max(1, perTick);
        this.done = done;
        if (refreshRedstone) {
            for (Op op : ops) {
                if (REFRESH.contains(op.data().getMaterial())) refresh.add(op);
            }
        }
    }

    public PasteJob withNotify(Player player) {
        this.notify = player;
        return this;
    }

    /** Ops for a build, bottom layer first. Air is skipped. */
    public static List<Op> buildOps(Build b, int ox, int oy, int oz) {
        Map<Integer, Build.SignText> signMap = new HashMap<>();
        for (Build.SignText st : b.signs) signMap.put(b.index(st.x(), st.y(), st.z()), st);

        List<Op> ops = new ArrayList<>();
        for (int y = 0; y < b.sy; y++) {
            for (int z = 0; z < b.sz; z++) {
                for (int x = 0; x < b.sx; x++) {
                    int idx = b.index(x, y, z);
                    BlockData bd = b.data(b.blocks[idx]);
                    if (bd.getMaterial().isAir()) continue;
                    ops.add(new Op(ox + x, oy + y, oz + z, bd, signMap.get(idx)));
                }
            }
        }
        return ops;
    }

    public static List<Op> platformOps(int minX, int minZ, int maxX, int maxZ, int y) {
        BlockData white = Material.WHITE_CONCRETE.createBlockData();
        List<Op> ops = new ArrayList<>();
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                ops.add(new Op(x, y, z, white, null));
            }
        }
        return ops;
    }

    @Override
    protected boolean work() {
        int n = 0;
        while (index < ops.size() && n < perTick) {
            apply(ops.get(index++));
            n++;
        }
        while (index >= ops.size() && refreshIndex < refresh.size() && n < perTick) {
            Op op = refresh.get(refreshIndex++);
            Block b = world.getBlockAt(op.x(), op.y(), op.z());
            b.setType(Material.AIR, false);
            b.setBlockData(op.data(), true);
            n++;
        }
        if (notify != null && notify.isOnline() && ++ticks % 10 == 0 && index < ops.size()) {
            notify.sendActionBar(Component.text("Building... " + (index * 100L / ops.size()) + "%",
                    NamedTextColor.AQUA));
        }
        return index >= ops.size() && refreshIndex >= refresh.size();
    }

    @Override
    protected void onFinish() {
        if (notify != null && notify.isOnline()) {
            notify.sendActionBar(Component.text("Build complete!", NamedTextColor.GREEN));
        }
        if (done != null) done.run();
    }

    private void apply(Op op) {
        Block b = world.getBlockAt(op.x(), op.y(), op.z());
        b.setBlockData(op.data(), false);
        if (op.sign() != null) {
            BlockState state = b.getState();
            if (state instanceof Sign sign) {
                for (int i = 0; i < 4; i++) {
                    sign.getSide(Side.FRONT).line(i, Component.text(op.sign().front()[i]));
                    sign.getSide(Side.BACK).line(i, Component.text(op.sign().back()[i]));
                }
                sign.update(true, false);
            }
        }
    }
}
