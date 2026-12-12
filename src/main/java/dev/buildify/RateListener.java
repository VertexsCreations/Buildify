package dev.buildify;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public final class RateListener implements Listener {
    private final BuildifyPlugin plugin;

    public RateListener(BuildifyPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(InventoryMoveItemEvent e) {
        plugin.rates().record(e.getDestination(), e.getItem());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPickup(InventoryPickupItemEvent e) {
        plugin.rates().record(e.getInventory(), e.getItem().getItemStack());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        plugin.rates().onQuit(e.getPlayer().getUniqueId());
    }
}
