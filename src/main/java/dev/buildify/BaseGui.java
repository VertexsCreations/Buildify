package dev.buildify;

import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

public abstract class BaseGui implements InventoryHolder {
    protected Inventory inv;

    @Override
    public Inventory getInventory() {
        return inv;
    }

    /** Called for clicks inside the top inventory. */
    public abstract void click(Player player, InventoryClickEvent event);

    public void open(Player player) {
        player.openInventory(inv);
    }
}
