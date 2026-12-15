package dev.buildify;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

public final class WandListener implements Listener {
    private final BuildifyPlugin plugin;

    public WandListener(BuildifyPlugin plugin) {
        this.plugin = plugin;
    }

    private boolean wand(ItemStack item) {
        return plugin.selections().isWand(item);
    }

    // ---------------------------------------------------------------- using the wand

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        SelectionManager sel = plugin.selections();
        if (!sel.isWand(e.getItem())) return;
        if (!e.getPlayer().hasPermission("buildify.tool")) return;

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

        sel.draw(p, s);

        if (!s.complete()) return;

        int dx = s.maxX() - s.minX() + 1;
        int dy = s.maxY() - s.minY() + 1;
        int dz = s.maxZ() - s.minZ() + 1;
        int max = plugin.getConfig().getInt("max-size", 48);
        if (dx > max || dy > max || dz > max) {
            Msg.error(p, "Too big: " + dx + "x" + dy + "x" + dz + " (max " + max + " per side). Pick the corner again.");
            if (left) s.has1 = false;
            else s.has2 = false;
            sel.draw(p, s);
            return;
        }

        // Selection done: the tool breaks.
        p.getInventory().setItemInMainHand(new ItemStack(Material.AIR));
        playBreakSound(p);
        Msg.ok(p, "Selection ready: " + dx + "x" + dy + "x" + dz
                + ". Now run /buildify sell <price> <category> [name]");
    }

    /** Both sound ids are played: one of them is the valid name on this version. */
    private static void playBreakSound(Player p) {
        Location l = p.getLocation();
        p.playSound(l, "entity.item.break", 1f, 1f);
        p.playSound(l, "item.break", 1f, 1f);
    }

    // ---------------------------------------------------------------- the wand can't be moved

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        boolean touches = wand(e.getCurrentItem()) || wand(e.getCursor());
        if (!touches && e.getClick() == ClickType.NUMBER_KEY && e.getHotbarButton() >= 0) {
            touches = wand(p.getInventory().getItem(e.getHotbarButton()));
        }
        if (!touches && e.getClick() == ClickType.SWAP_OFFHAND) {
            touches = wand(p.getInventory().getItemInOffHand());
        }
        if (touches) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrag(InventoryDragEvent e) {
        if (wand(e.getOldCursor())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrop(PlayerDropItemEvent e) {
        if (wand(e.getItemDrop().getItemStack())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onSwapHands(PlayerSwapHandItemsEvent e) {
        if (wand(e.getMainHandItem()) || wand(e.getOffHandItem())) e.setCancelled(true);
    }

    /** No wands in item frames or on armor stands. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onEntityUse(PlayerInteractEntityEvent e) {
        if (wand(e.getPlayer().getInventory().getItem(e.getHand()))) e.setCancelled(true);
    }

    /** No crafting with the wand (blaze rod makes blaze powder). */
    @EventHandler(priority = EventPriority.HIGH)
    public void onCraft(PrepareItemCraftEvent e) {
        for (ItemStack it : e.getInventory().getMatrix()) {
            if (wand(it)) {
                e.getInventory().setResult(null);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent e) {
        e.getDrops().removeIf(this::wand);
    }
}
