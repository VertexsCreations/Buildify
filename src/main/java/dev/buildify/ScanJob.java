package dev.buildify;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Sign;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.sign.SignSide;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Scans a region into a Build over several ticks. */
public final class ScanJob extends TickJob {
    private final World world;
    private final int minX, minY, minZ, sx, sy, sz, perTick;
    private final Consumer<Build> done;

    private final Map<BlockData, Integer> palette = new HashMap<>();
    private final List<BlockData> paletteList = new ArrayList<>();
    private final int[] blocks;
    private final List<Build.SignText> signs = new ArrayList<>();
    private int pos;

    public ScanJob(World world, int minX, int minY, int minZ, int sx, int sy, int sz,
                   int perTick, Consumer<Build> done) {
        this.world = world;
        this.minX = minX;
        this.minY = minY;
        this.minZ = minZ;
        this.sx = sx;
        this.sy = sy;
        this.sz = sz;
        this.perTick = perTick;
        this.done = done;
        this.blocks = new int[sx * sy * sz];
    }

    @Override
    protected boolean work() {
        int n = 0;
        while (pos < blocks.length && n < perTick) {
            int x = pos % sx;
            int z = (pos / sx) % sz;
            int y = pos / (sx * sz);
            Block b = world.getBlockAt(minX + x, minY + y, minZ + z);
            BlockData bd = b.getBlockData();
            Integer idx = palette.get(bd);
            if (idx == null) {
                idx = paletteList.size();
                palette.put(bd, idx);
                paletteList.add(bd);
            }
            blocks[pos] = idx;
            if (Tag.ALL_SIGNS.isTagged(bd.getMaterial()) && b.getState() instanceof Sign sign) {
                signs.add(new Build.SignText(x, y, z,
                        lines(sign.getSide(org.bukkit.block.sign.Side.FRONT)),
                        lines(sign.getSide(org.bukkit.block.sign.Side.BACK))));
            }
            pos++;
            n++;
        }
        return pos >= blocks.length;
    }

    @Override
    protected void onFinish() {
        String[] pal = new String[paletteList.size()];
        for (int i = 0; i < pal.length; i++) pal[i] = paletteList.get(i).getAsString();
        done.accept(new Build(sx, sy, sz, pal, blocks, signs));
    }

    private static String[] lines(SignSide side) {
        String[] a = new String[4];
        for (int i = 0; i < 4; i++) {
            a[i] = PlainTextComponentSerializer.plainText().serialize(side.line(i));
        }
        return a;
    }
}
