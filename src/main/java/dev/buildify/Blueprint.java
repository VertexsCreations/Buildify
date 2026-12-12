package dev.buildify;

import org.bukkit.Material;

import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;

/** Server-side record behind a blueprint item. One use only. */
public final class Blueprint {
    public final UUID id;
    public final String buildId;
    public final String name;
    public final UUID owner;
    public final int sx, sy, sz;
    public final Map<Material, Integer> deposits = new EnumMap<>(Material.class);

    public Blueprint(UUID id, String buildId, String name, UUID owner, int sx, int sy, int sz) {
        this.id = id;
        this.buildId = buildId;
        this.name = name;
        this.owner = owner;
        this.sx = sx;
        this.sy = sy;
        this.sz = sz;
    }
}
