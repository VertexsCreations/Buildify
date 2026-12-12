package dev.buildify;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

public final class WandListener implements Listener {
    private final BuildifyPlugin plugin;

    public WandListener(BuildifyPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        SelectionManager sel = plugin.selections();
        if (!sel.isWand(e.getItem())) return;

        Action a = e.getAction();
        boolean left = a == Action.LEFT_CLICK_BLOCK;
        boolean right = a == Action.RIGHT_CLICK_BLOCK;
        if (!left && !right) return;
        e.setCancelled(true);

        Block b = e.getClickedBlock();
        if (b == null) return;
        Player p = e.getPlayer();
        SelectionManager.Selection s = sel.getOrCreate(p.getUniqueId());
        if (s.worldId != null && !s.worldId.equals(b.getWorld().getUID())) s.reset();
        s.worldId = b.getWorld().getUID();

        if (left) {
            s.x1 = b.getX();
            s.y1 = b.getY();
            s.z1 = b.getZ();
            s.has1 = true;
            Msg.info(p, "Corner 1 set: " + b.getX() + ", " + b.getY() + ", " + b.getZ());
        } else {
            s.x2 = b.getX();
            s.y2 = b.getY();
            s.z2 = b.getZ();
            s.has2 = true;
            Msg.info(p, "Corner 2 set: " + b.getX() + ", " + b.getY() + ", " + b.getZ());
        }

        if (!s.complete()) return;

        int dx = s.maxX() - s.minX() + 1;
        int dy = s.maxY() - s.minY() + 1;
        int dz = s.maxZ() - s.minZ() + 1;
        int max = plugin.getConfig().getInt("max-size", 48);
        if (dx > max || dy > max || dz > max) {
            Msg.error(p, "Too big: " + dx + "x" + dy + "x" + dz + " (max " + max + " per side). Pick the corner again.");
            if (left) s.has1 = false;
            else s.has2 = false;
            return;
        }

        // Selection done: the tool breaks.
        p.getInventory().setItemInMainHand(new ItemStack(Material.AIR));
        playBreakSound(p);
        Msg.ok(p, "Selection ready: " + dx + "x" + dy + "x" + dz
                + ". Now run /buildify sell <price> [name]");
    }

    /** Both sound ids are played: one of them is the valid name on this version. */
    private static void playBreakSound(Player p) {
        Location l = p.getLocation();
        p.playSound(l, "entity.item.break", 1f, 1f);
        p.playSound(l, "item.break", 1f, 1f);
    }
}
