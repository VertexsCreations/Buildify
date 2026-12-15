package dev.buildify;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Everything about a player that a preview changes, so it can be put back (also after a crash). */
public final class SavedState {
    private final GameMode mode;
    private final Location back;
    private final ItemStack[] storage;
    private final ItemStack[] armor;
    private final ItemStack[] extra;
    private final int level;
    private final float exp;
    private final boolean invulnerable;
    private final boolean allowFlight;
    private final boolean flying;

    private SavedState(GameMode mode, Location back, ItemStack[] storage, ItemStack[] armor, ItemStack[] extra,
                       int level, float exp, boolean invulnerable,
                       boolean allowFlight, boolean flying) {
        this.mode = mode;
        this.back = back;
        this.storage = storage;
        this.armor = armor;
        this.extra = extra;
        this.level = level;
        this.exp = exp;
        this.invulnerable = invulnerable;
        this.allowFlight = allowFlight;
        this.flying = flying;
    }

    public static SavedState capture(Player p) {
        PlayerInventory inv = p.getInventory();
        return new SavedState(p.getGameMode(), p.getLocation().clone(),
                copy(inv.getStorageContents(), 36), copy(inv.getArmorContents(), 4), copy(inv.getExtraContents(), 1),
                p.getLevel(), p.getExp(), p.isInvulnerable(), p.getAllowFlight(), p.isFlying());
    }

    /** Puts the player back exactly as captured (inventory, xp, mode, location). */
    public void apply(Player p) {
        PlayerInventory inv = p.getInventory();
        inv.clear();
        inv.setStorageContents(copy(storage, 36));
        inv.setArmorContents(copy(armor, 4));
        inv.setExtraContents(copy(extra, 1));
        p.setLevel(level);
        p.setExp(exp);
        p.setInvulnerable(invulnerable);
        p.setGameMode(mode);
        Location target = back;
        if (target.getWorld() == null) target = Bukkit.getWorlds().get(0).getSpawnLocation();
        p.teleport(target);
        reapplyFlight(p);
    }

    /**
     * Gives back the flight state the player had. Without this, players who could fly
     * (creative, or a fly plugin) can end up floating without permission and get kicked.
     */
    public void reapplyFlight(Player p) {
        boolean allow = allowFlight || mode == GameMode.CREATIVE || mode == GameMode.SPECTATOR;
        p.setFlying(false);
        p.setAllowFlight(allow);
        if (allow && flying) p.setFlying(true);
        p.setFallDistance(0f);
    }

    public void write(File f) throws IOException {
        YamlConfiguration y = new YamlConfiguration();
        y.set("mode", mode.name());
        y.set("world", back.getWorld() == null ? "" : back.getWorld().getName());
        y.set("x", back.getX());
        y.set("y", back.getY());
        y.set("z", back.getZ());
        y.set("yaw", (double) back.getYaw());
        y.set("pitch", (double) back.getPitch());
        y.set("storage", Arrays.asList(storage));
        y.set("armor", Arrays.asList(armor));
        y.set("extra", Arrays.asList(extra));
        y.set("level", level);
        y.set("exp", (double) exp);
        y.set("invulnerable", invulnerable);
        y.set("allow-flight", allowFlight);
        y.set("flying", flying);
        y.save(f);
    }

    public static SavedState read(File f) {
        if (!f.exists()) return null;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
        GameMode mode;
        try {
            mode = GameMode.valueOf(y.getString("mode", "SURVIVAL"));
        } catch (IllegalArgumentException ex) {
            mode = GameMode.SURVIVAL;
        }
        World w = Bukkit.getWorld(y.getString("world", ""));
        Location back = new Location(w, y.getDouble("x"), y.getDouble("y"), y.getDouble("z"),
                (float) y.getDouble("yaw"), (float) y.getDouble("pitch"));
        return new SavedState(mode, back,
                readItems(y, "storage", 36), readItems(y, "armor", 4), readItems(y, "extra", 1),
                y.getInt("level"), (float) y.getDouble("exp"), y.getBoolean("invulnerable", false),
                y.getBoolean("allow-flight", false), y.getBoolean("flying", false));
    }

    private static ItemStack[] readItems(YamlConfiguration y, String path, int size) {
        List<?> list = y.getList(path);
        ItemStack[] out = new ItemStack[size];
        if (list == null) return out;
        List<ItemStack> items = new ArrayList<>();
        for (Object o : list) items.add(o instanceof ItemStack i ? i : null);
        for (int i = 0; i < size && i < items.size(); i++) out[i] = items.get(i);
        return out;
    }

    private static ItemStack[] copy(ItemStack[] src, int size) {
        ItemStack[] out = new ItemStack[size];
        for (int i = 0; i < size && i < src.length; i++) {
            out[i] = src[i] == null ? null : src[i].clone();
        }
        return out;
    }
}
