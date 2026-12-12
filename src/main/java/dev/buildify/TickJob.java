package dev.buildify;

import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

/** A job that does a little work every tick until it is finished. */
public abstract class TickJob {
    private BukkitTask task;
    private boolean finished;

    /** Does one tick of work. Returns true when everything is done. */
    protected abstract boolean work();

    protected void onFinish() {}

    public final void start(Plugin plugin) {
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    private void tick() {
        if (finished) return;
        if (work()) complete();
    }

    private void complete() {
        finished = true;
        if (task != null) task.cancel();
        onFinish();
    }

    /** Runs all remaining work right now (used on shutdown). */
    public final void finishNow() {
        while (!finished) {
            if (work()) complete();
        }
    }

    /** Stops the job without running onFinish. */
    public final void cancel() {
        finished = true;
        if (task != null) task.cancel();
    }

    public final boolean isFinished() {
        return finished;
    }
}
