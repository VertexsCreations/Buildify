package dev.buildify;

import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;

/** Sets every block in a box to air, over several ticks. */
public final class ClearJob extends TickJob {
    private final World world;
    private final int minX, minY, minZ, sx, sy, sz, perTick;
    private final long total;
    private final Runnable done;
    private long pos;

    /** region = {minX, minY, minZ, maxX, maxY, maxZ} */
    public ClearJob(World world, int[] region, int perTick, Runnable done) {
        this.world = world;
        this.minX = region[0];
        this.minY = region[1];
        this.minZ = region[2];
        this.sx = region[3] - region[0] + 1;
        this.sy = region[4] - region[1] + 1;
        this.sz = region[5] - region[2] + 1;
        this.total = (long) sx * sy * sz;
        this.perTick = Math.max(1, perTick);
        this.done = done;
    }

    @Override
    protected boolean work() {
        int n = 0;
        while (pos < total && n < perTick) {
            int x = (int) (pos % sx);
            int z = (int) ((pos / sx) % sz);
            int y = (int) (pos / ((long) sx * sz));
            Block b = world.getBlockAt(minX + x, minY + y, minZ + z);
            if (!b.getType().isAir()) b.setType(Material.AIR, false);
            pos++;
            n++;
        }
        return pos >= total;
    }

    @Override
    protected void onFinish() {
        if (done != null) done.run();
    }
}
