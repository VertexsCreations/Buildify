package dev.buildify;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

public final class BlueprintListener implements Listener {
    private final BuildifyPlugin plugin;

    public BlueprintListener(BuildifyPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        Action a = e.getAction();
        if (a != Action.RIGHT_CLICK_AIR && a != Action.RIGHT_CLICK_BLOCK) return;
        if (!plugin.blueprints().isBlueprintItem(e.getItem())) return;

        e.setCancelled(true);
        Player p = e.getPlayer();
        if (!p.hasPermission("buildify.paste")) {
            Msg.error(p, "You don't have permission to use blueprints (buildify.paste).");
            return;
        }
        Blueprint bp = plugin.blueprints().fromItem(e.getItem());
        if (bp == null) {
            Msg.error(p, "This blueprint is no longer valid (already used or removed).");
            return;
        }
        Build build = plugin.storage().load(bp.buildId);
        if (build == null) {
            Msg.error(p, "This build's data is missing. Tell an admin.");
            return;
        }
        if (p.isSneaking()) {
            new MaterialsGui(plugin, bp, build).open(p);
        } else {
            plugin.pastes().tryPaste(p, bp);
        }
    }
}
