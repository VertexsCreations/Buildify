package dev.buildify;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Aiming, space checks and pasting for blueprint items. */
public final class PasteManager {
    private record Target(World world, int ox, int oy, int oz, int sx, int sy, int sz,
                          String key, String problem, long checkedAt) {
        boolean free() {
            return problem == null;
        }
    }

    private final BuildifyPlugin plugin;
    private final Map<UUID, Target> targets = new HashMap<>();
    private final List<TickJob> jobs = new ArrayList<>();

    public PasteManager(BuildifyPlugin plugin) {
        this.plugin = plugin;
    }

    public void startTask() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 5L);
    }

    /** On shutdown: finish every running paste instantly so nothing is left half built. */
    public void finishAll() {
        for (TickJob job : new ArrayList<>(jobs)) job.finishNow();
        jobs.clear();
    }

    private void tick() {
        jobs.removeIf(TickJob::isFinished);
        for (Player p : Bukkit.getOnlinePlayers()) {
            Blueprint bp = plugin.blueprints().fromItem(p.getInventory().getItemInMainHand());
            if (bp == null) {
                targets.remove(p.getUniqueId());
                plugin.outlines().hide(p, "blueprint");
                continue;
            }
            Target t = compute(p, bp);
            if (t == null) {
                plugin.outlines().hide(p, "blueprint");
                p.sendActionBar(Component.text("Look at a block to aim the blueprint", NamedTextColor.GRAY));
                continue;
            }
            plugin.outlines().show(p, "blueprint", t.world(), t.ox(), t.oy(), t.oz(),
                    t.ox() + t.sx(), t.oy() + t.sy(), t.oz() + t.sz(),
                    t.free() ? OutlineManager.Tint.GREEN : OutlineManager.Tint.RED,
                    t.sx() + " x " + t.sy() + " x " + t.sz());
            if (!t.free()) {
                p.sendActionBar(Component.text(t.problem(), NamedTextColor.RED));
            } else {
                Build build = plugin.storage().load(bp.buildId);
                if (build != null && BlueprintManager.isComplete(build, bp)) {
                    p.sendActionBar(Component.text("Ready: right click to build", NamedTextColor.GREEN));
                } else {
                    p.sendActionBar(Component.text("Missing materials: shift + right click", NamedTextColor.YELLOW));
                }
            }
        }
    }

    private Target compute(Player p, Blueprint bp) {
        Block b = p.getTargetBlockExact(24);
        if (b == null) {
            targets.remove(p.getUniqueId());
            return null;
        }
        World w = b.getWorld();
        int ox = b.getX() - bp.sx / 2;
        int oy = b.getY() + 1;
        int oz = b.getZ() - bp.sz / 2;
        String key = w.getUID() + ":" + ox + ":" + oy + ":" + oz + ":" + bp.id;
        long now = System.currentTimeMillis();
        Target old = targets.get(p.getUniqueId());
        if (old != null && old.key().equals(key) && now - old.checkedAt() < 1000) return old;
        Target t = new Target(w, ox, oy, oz, bp.sx, bp.sy, bp.sz, key,
                checkSpace(w, ox, oy, oz, bp.sx, bp.sy, bp.sz), now);
        targets.put(p.getUniqueId(), t);
        return t;
    }

    /** Returns null if the whole box is free, otherwise a message. */
    private String checkSpace(World w, int ox, int oy, int oz, int sx, int sy, int sz) {
        if (oy < w.getMinHeight() || oy + sy > w.getMaxHeight()) {
            return "The build would go outside the world height";
        }
        for (int cx = ox >> 4; cx <= (ox + sx - 1) >> 4; cx++) {
            for (int cz = oz >> 4; cz <= (oz + sz - 1) >> 4; cz++) {
                if (!w.isChunkLoaded(cx, cz)) return "This area is not loaded yet";
            }
        }
        for (int y = 0; y < sy; y++) {
            for (int z = 0; z < sz; z++) {
                for (int x = 0; x < sx; x++) {
                    Block b = w.getBlockAt(ox + x, oy + y, oz + z);
                    if (!(b.isEmpty() || b.isReplaceable())) {
                        return "No space: blocks in the way (e.g. at " + b.getX() + ", " + b.getY() + ", " + b.getZ() + ")";
                    }
                }
            }
        }
        return null;
    }

    /** A cheap test: fire break events at a few points so protection plugins can say no. */
    private boolean canBuild(Player p, World w, int ox, int oy, int oz, int sx, int sy, int sz) {
        int[][] points = {
                {ox, oy, oz}, {ox + sx - 1, oy, oz}, {ox, oy, oz + sz - 1}, {ox + sx - 1, oy, oz + sz - 1},
                {ox + sx / 2, oy + sy / 2, oz + sz / 2}
        };
        for (int[] pt : points) {
            BlockBreakEvent ev = new BlockBreakEvent(w.getBlockAt(pt[0], pt[1], pt[2]), p);
            ev.setDropItems(false);
            Bukkit.getPluginManager().callEvent(ev);
            if (ev.isCancelled()) return false;
        }
        return true;
    }

    public void tryPaste(Player p, Blueprint bp) {
        Build build = plugin.storage().load(bp.buildId);
        if (build == null) {
            Msg.error(p, "This build's data is missing. Tell an admin.");
            return;
        }
        if (!BlueprintManager.isComplete(build, bp)) {
            Msg.error(p, "You still need materials. Shift + right click the blueprint to add them.");
            return;
        }
        Block target = p.getTargetBlockExact(24);
        if (target == null) {
            Msg.error(p, "Look at a block to choose where to build.");
            return;
        }
        World w = target.getWorld();
        int ox = target.getX() - bp.sx / 2;
        int oy = target.getY() + 1;
        int oz = target.getZ() - bp.sz / 2;

        String problem = checkSpace(w, ox, oy, oz, bp.sx, bp.sy, bp.sz);
        if (problem != null) {
            Msg.error(p, problem);
            return;
        }
        if (plugin.getConfig().getBoolean("paste.protection-check", true)
                && !canBuild(p, w, ox, oy, oz, bp.sx, bp.sy, bp.sz)) {
            Msg.error(p, "You can't build here.");
            return;
        }
        if (!removeItem(p, bp)) {
            Msg.error(p, "Hold the blueprint in your inventory to use it.");
            return;
        }

        // The blueprint is used up before the first block is placed.
        plugin.blueprints().delete(bp.id);
        targets.remove(p.getUniqueId());
        plugin.outlines().hide(p, "blueprint");

        int perTick = plugin.getConfig().getInt("paste.blocks-per-tick", 400);
        PasteJob job = new PasteJob(w, PasteJob.buildOps(build, ox, oy, oz), perTick,
                plugin.getConfig().getBoolean("paste.refresh-redstone", true), null).withNotify(p);
        jobs.add(job);
        job.start(plugin);
        Msg.ok(p, "Building started!");
    }

    private boolean removeItem(Player p, Blueprint bp) {
        PlayerInventory inv = p.getInventory();
        ItemStack[] contents = inv.getContents();
        for (int i = 0; i < contents.length; i++) {
            Blueprint found = plugin.blueprints().fromItem(contents[i]);
            if (found != null && found.id.equals(bp.id)) {
                inv.setItem(i, null);
                return true;
            }
        }
        return false;
    }
}
