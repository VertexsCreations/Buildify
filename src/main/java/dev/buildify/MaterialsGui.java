package dev.buildify;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Materials checklist: red until deposited, green when complete. */
public final class MaterialsGui extends BaseGui {
    private static final int PER_PAGE = 45;

    private final BuildifyPlugin plugin;
    private final UUID blueprintId;
    private final Build build;
    private final List<Map.Entry<Material, Integer>> entries;
    private int page;

    public MaterialsGui(BuildifyPlugin plugin, Blueprint bp, Build build) {
        this.plugin = plugin;
        this.blueprintId = bp.id;
        this.build = build;
        this.entries = new ArrayList<>(build.materials().entrySet());
        this.inv = Bukkit.createInventory(this, 54, Component.text("Materials: " + bp.name));
        render();
    }

    private void render() {
        Blueprint bp = plugin.blueprints().get(blueprintId);
        inv.clear();
        if (bp == null) return;

        for (int i = 0; i < PER_PAGE; i++) {
            int idx = page * PER_PAGE + i;
            if (idx >= entries.size()) break;
            Material m = entries.get(idx).getKey();
            int need = entries.get(idx).getValue();
            int have = bp.deposits.getOrDefault(m, 0);
            boolean done = have >= need;

            ItemStack it = new ItemStack(m, Math.max(1, Math.min(64, need)));
            ItemMeta meta = it.getItemMeta();
            meta.displayName(Msg.item(Msg.pretty(m), done ? NamedTextColor.GREEN : NamedTextColor.RED));
            meta.lore(List.of(
                    Msg.item("Deposited: " + Math.min(have, need) + " / " + need,
                            done ? NamedTextColor.GREEN : NamedTextColor.RED),
                    Msg.item("Left click: deposit from your inventory", NamedTextColor.GRAY),
                    Msg.item("Right click: take back a stack", NamedTextColor.GRAY)));
            if (done) meta.setEnchantmentGlintOverride(true);
            it.setItemMeta(meta);
            inv.setItem(i, it);
        }

        for (int i = 45; i < 54; i++) inv.setItem(i, Items.filler());
        if (page > 0) inv.setItem(45, Items.make(Material.ARROW, Msg.item("Previous page", NamedTextColor.YELLOW), null));
        if ((page + 1) * PER_PAGE < entries.size()) {
            inv.setItem(53, Items.make(Material.ARROW, Msg.item("Next page", NamedTextColor.YELLOW), null));
        }
        inv.setItem(47, Items.make(Material.HOPPER, Msg.item("Deposit everything possible", NamedTextColor.AQUA), null));

        long needTotal = 0, haveTotal = 0;
        for (Map.Entry<Material, Integer> e : entries) {
            needTotal += e.getValue();
            haveTotal += Math.min(e.getValue(), bp.deposits.getOrDefault(e.getKey(), 0));
        }
        int percent = needTotal == 0 ? 100 : (int) (haveTotal * 100 / needTotal);
        inv.setItem(50, Items.make(Material.BOOK, Msg.item("Progress: " + percent + "%", NamedTextColor.WHITE),
                List.of(Msg.item(haveTotal + " / " + needTotal + " items", NamedTextColor.GRAY))));

        boolean ready = BlueprintManager.isComplete(build, bp);
        if (ready) {
            inv.setItem(49, Items.make(Material.LIME_CONCRETE, Msg.item("Build it!", NamedTextColor.GREEN),
                    List.of(Msg.item("Aim at the ground first. Needs free space.", NamedTextColor.GRAY))));
        } else {
            inv.setItem(49, Items.make(Material.GRAY_CONCRETE, Msg.item("Not ready", NamedTextColor.DARK_GRAY),
                    List.of(Msg.item("Deposit all materials first", NamedTextColor.GRAY))));
        }
    }

    @Override
    public void click(Player p, InventoryClickEvent e) {
        Blueprint bp = plugin.blueprints().get(blueprintId);
        if (bp == null) {
            p.closeInventory();
            return;
        }
        int slot = e.getSlot();
        if (slot < PER_PAGE) {
            int idx = page * PER_PAGE + slot;
            if (idx >= entries.size()) return;
            Material m = entries.get(idx).getKey();
            int need = entries.get(idx).getValue();
            ClickType click = e.getClick();
            if (click == ClickType.LEFT || click == ClickType.SHIFT_LEFT) {
                deposit(p, bp, m, need);
            } else if (click == ClickType.RIGHT || click == ClickType.SHIFT_RIGHT) {
                withdraw(p, bp, m);
            }
            plugin.blueprints().markDirty();
            render();
        } else if (slot == 45 && page > 0) {
            page--;
            render();
        } else if (slot == 53 && (page + 1) * PER_PAGE < entries.size()) {
            page++;
            render();
        } else if (slot == 47) {
            for (Map.Entry<Material, Integer> en : entries) deposit(p, bp, en.getKey(), en.getValue());
            plugin.blueprints().markDirty();
            render();
        } else if (slot == 49) {
            if (BlueprintManager.isComplete(build, bp)) {
                Bukkit.getScheduler().runTask(plugin, () -> {
                    p.closeInventory();
                    plugin.pastes().tryPaste(p, bp);
                });
            } else {
                Msg.error(p, "Not all materials are deposited yet.");
            }
        }
    }

    private void deposit(Player p, Blueprint bp, Material m, int need) {
        int missing = need - bp.deposits.getOrDefault(m, 0);
        if (missing <= 0) return;
        int moved = 0;
        ItemStack[] contents = p.getInventory().getStorageContents();
        for (int i = 0; i < contents.length && moved < missing; i++) {
            ItemStack s = contents[i];
            if (s == null || s.getType() != m || s.hasItemMeta()) continue;
            int take = Math.min(s.getAmount(), missing - moved);
            s.setAmount(s.getAmount() - take);
            moved += take;
            if (s.getAmount() <= 0) contents[i] = null;
        }
        p.getInventory().setStorageContents(contents);
        if (moved > 0) bp.deposits.merge(m, moved, Integer::sum);
    }

    private void withdraw(Player p, Blueprint bp, Material m) {
        int have = bp.deposits.getOrDefault(m, 0);
        if (have <= 0) return;
        int give = Math.min(64, have);
        Map<Integer, ItemStack> left = p.getInventory().addItem(new ItemStack(m, give));
        int notAdded = 0;
        for (ItemStack s : left.values()) notAdded += s.getAmount();
        int moved = give - notAdded;
        if (moved <= 0) return;
        int remaining = have - moved;
        if (remaining <= 0) bp.deposits.remove(m);
        else bp.deposits.put(m, remaining);
    }
}
