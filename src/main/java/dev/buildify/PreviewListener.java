package dev.buildify;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Locale;

public final class PreviewListener implements Listener {
    private final BuildifyPlugin plugin;

    public PreviewListener(BuildifyPlugin plugin) {
        this.plugin = plugin;
    }

    private boolean previewing(Player p) {
        return plugin.previews().isPreviewing(p);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        plugin.previews().onJoin(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        plugin.previews().onQuit(e.getPlayer());
    }

    // Adventure mode already blocks these; this is a second lock.
    @EventHandler
    public void onPlace(BlockPlaceEvent e) {
        if (previewing(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onBreak(BlockBreakEvent e) {
        if (previewing(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onBucketEmpty(PlayerBucketEmptyEvent e) {
        if (previewing(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onBucketFill(PlayerBucketFillEvent e) {
        if (previewing(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (previewing(e.getPlayer())) e.setCancelled(true);
    }

    /** Whatever a previewing player holds is wiped on exit, so nothing may drop or give xp. */
    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        if (previewing(e.getEntity())) {
            e.getDrops().clear();
            e.setDroppedExp(0);
        }
    }

    @EventHandler
    public void onCommand(PlayerCommandPreprocessEvent e) {
        Player p = e.getPlayer();
        if (!previewing(p)) return;
        String msg = e.getMessage().toLowerCase(Locale.ROOT);
        if (msg.startsWith("/buildify") || msg.startsWith("/bfy")) return;
        if (p.hasPermission("buildify.bypass.preview-commands")) return;
        e.setCancelled(true);
        Msg.error(p, "Commands are disabled while previewing. Walk into the EXIT portal or use /buildify exit.");
    }
}
