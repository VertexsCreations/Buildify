package dev.buildify;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Difficulty;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Preview in a void world: Adventure mode (can't place or break), empty inventory and xp,
 * hidden from the tab list, so the player can walk around and test a farm.
 * Walk into the red EXIT portal to leave. Everything about the player (inventory, xp, mode,
 * location) is saved to disk first, so a crash can't lose anything.
 */
public final class PreviewManager {
    private static final int SPACING = 512;
    private static final Particle.DustOptions RED_DUST = new Particle.DustOptions(Color.RED, 1.6f);

    private static final class Session {
        UUID playerId;
        Listing listing;
        int slot;
        Location spawn;
        Location exit;
        Location center;
        double maxDistSq;
        SavedState saved;
        final List<TextDisplay> displays = new ArrayList<>();
        PasteJob paste;
    }

    private final BuildifyPlugin plugin;
    private final Map<UUID, Session> sessions = new HashMap<>();
    private final Map<Integer, int[]> slotRegions = new HashMap<>();
    private final TreeSet<Integer> freeSlots = new TreeSet<>();
    private final List<ClearJob> clearJobs = new ArrayList<>();
    private final File stateDir;
    private final File slotsFile;
    private int nextSlot;

    public PreviewManager(BuildifyPlugin plugin) {
        this.plugin = plugin;
        this.stateDir = new File(plugin.getDataFolder(), "previews");
        this.slotsFile = new File(plugin.getDataFolder(), "preview-slots.yml");
        stateDir.mkdirs();
        loadSlots();
    }

    // ---------------------------------------------------------------- slots

    private void loadSlots() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(slotsFile);
        ConfigurationSection s = y.getConfigurationSection("slots");
        if (s == null) return;
        for (String k : s.getKeys(false)) {
            List<Integer> l = s.getIntegerList(k);
            if (l.size() != 6) continue;
            try {
                int slot = Integer.parseInt(k);
                slotRegions.put(slot, l.stream().mapToInt(Integer::intValue).toArray());
                nextSlot = Math.max(nextSlot, slot + 1);
            } catch (NumberFormatException ignored) {
                // skip
            }
        }
    }

    private void saveSlots() {
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<Integer, int[]> e : slotRegions.entrySet()) {
            y.set("slots." + e.getKey(), Arrays.stream(e.getValue()).boxed().toList());
        }
        try {
            y.save(slotsFile);
        } catch (IOException ex) {
            plugin.getLogger().log(Level.WARNING, "Could not save preview-slots.yml", ex);
        }
    }

    public void startTasks() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 5L);
        // After a crash, slots may still hold blocks: clean them shortly after startup.
        Bukkit.getScheduler().runTaskLater(plugin, this::recoverStale, 100L);
    }

    private void recoverStale() {
        if (slotRegions.isEmpty()) return;
        World world = world();
        if (world == null) return;
        for (Map.Entry<Integer, int[]> e : new ArrayList<>(slotRegions.entrySet())) {
            int slot = e.getKey();
            boolean inUse = sessions.values().stream().anyMatch(s -> s.slot == slot);
            if (inUse) continue;
            startClear(world, slot, e.getValue(), false);
        }
    }

    private void startClear(World world, int slot, int[] region, boolean instant) {
        // Mobs, dropped items and anything else the farm produced go away too.
        BoundingBox box = new BoundingBox(region[0], region[1] - 5, region[2],
                region[3] + 1, region[4] + 64, region[5] + 1);
        for (Entity en : world.getNearbyEntities(box)) {
            if (!(en instanceof Player)) en.remove();
        }
        int perTick = plugin.getConfig().getInt("preview.clear-blocks-per-tick", 20000);
        ClearJob job = new ClearJob(world, region, perTick, () -> {
            slotRegions.remove(slot);
            freeSlots.add(slot);
            saveSlots();
        });
        clearJobs.add(job);
        if (instant) job.finishNow();
        else job.start(plugin);
    }

    // ---------------------------------------------------------------- world

    private World world() {
        String name = plugin.getConfig().getString("preview.world", "buildify_preview");
        World w = Bukkit.getWorld(name);
        if (w != null) return w;
        try {
            WorldCreator wc = new WorldCreator(name);
            wc.generator(new VoidGenerator());
            wc.environment(World.Environment.NORMAL);
            w = wc.createWorld();
        } catch (Exception ex) {
            plugin.getLogger().log(Level.WARNING, "Could not create preview world " + name, ex);
            return null;
        }
        if (w != null) {
            boolean mobs = plugin.getConfig().getBoolean("preview.allow-mob-spawning", true);
            w.setSpawnFlags(mobs, mobs);
            w.setDifficulty(mobs ? Difficulty.NORMAL : Difficulty.PEACEFUL);
            w.setTime(6000);
            w.setStorm(false);
        }
        return w;
    }

    // ---------------------------------------------------------------- queries

    public boolean isPreviewing(Player p) {
        return sessions.containsKey(p.getUniqueId());
    }

    public Listing listingOf(Player p) {
        Session s = sessions.get(p.getUniqueId());
        return s == null ? null : s.listing;
    }

    // ---------------------------------------------------------------- start

    public void start(Player p, Listing l) {
        if (!p.hasPermission("buildify.preview")) {
            Msg.error(p, "You can't preview builds.");
            return;
        }
        if (sessions.containsKey(p.getUniqueId())) {
            Msg.error(p, "You are already previewing a build.");
            return;
        }
        World world = world();
        if (world == null) {
            Msg.error(p, "The preview world is not available. Tell an admin.");
            return;
        }
        Build build = plugin.storage().load(l.id());
        if (build == null) {
            Msg.error(p, "This build's data is missing. Tell an admin.");
            return;
        }

        // Save the player's real state to disk first. If that fails, nothing changes.
        SavedState saved = SavedState.capture(p);
        try {
            saved.write(stateFile(p.getUniqueId()));
        } catch (IOException ex) {
            plugin.getLogger().log(Level.WARNING, "Could not save state for " + p.getName(), ex);
            Msg.error(p, "Could not save your inventory, so the preview was cancelled.");
            return;
        }

        int slot = freeSlots.isEmpty() ? nextSlot++ : freeSlots.pollFirst();
        int margin = Math.max(12, plugin.getConfig().getInt("preview.platform-margin", 12));
        int py = plugin.getConfig().getInt("preview.platform-y", 100);
        int ox = slot * SPACING - build.sx / 2;
        int oz = -build.sz / 2;
        int oy = py + 1;

        int minX = ox - margin, maxX = ox + build.sx - 1 + margin;
        int minZ = oz - margin, maxZ = oz + build.sz - 1 + margin;
        int[] region = {minX, py, minZ, maxX, oy + build.sy + 2, maxZ};
        slotRegions.put(slot, region);
        saveSlots();

        double cx = ox + build.sx / 2.0;
        double cz = oz + build.sz / 2.0;

        Session s = new Session();
        s.playerId = p.getUniqueId();
        s.listing = l;
        s.slot = slot;
        s.saved = saved;
        s.spawn = new Location(world, cx, oy, oz + build.sz + 6, 180f, 0f);
        s.exit = new Location(world, cx, oy, oz + build.sz + 10);
        s.center = new Location(world, cx, oy + build.sy / 2.0, cz);
        double radius = Math.max(build.sx, Math.max(build.sy, build.sz))
                + plugin.getConfig().getInt("preview.max-distance", 40);
        s.maxDistSq = radius * radius;
        sessions.put(p.getUniqueId(), s);

        p.closeInventory();
        if (!p.teleport(s.spawn)) {
            Msg.error(p, "Could not teleport you to the preview.");
            finish(s, p, false);
            return;
        }
        hideFromOthers(p);

        // Adventure mode, nothing in the inventory, no xp, can't be hurt.
        p.getInventory().clear();
        p.setLevel(0);
        p.setExp(0f);
        p.setInvulnerable(true);
        p.setGameMode(GameMode.ADVENTURE);
        p.setFlying(false);
        p.setAllowFlight(false);

        // Platform first, then the build layer by layer.
        List<PasteJob.Op> ops = new ArrayList<>(PasteJob.platformOps(minX, minZ, maxX, maxZ, py));
        ops.addAll(PasteJob.buildOps(build, ox, oy, oz));
        int perTick = plugin.getConfig().getInt("paste.blocks-per-tick", 400);
        s.paste = new PasteJob(world, ops, perTick,
                plugin.getConfig().getBoolean("paste.refresh-redstone", true), null);
        s.paste.start(plugin);

        // Floating texts, only visible to this player.
        s.displays.add(spawnText(world, s.exit.clone().add(0, 4.4, 0),
                Component.text("EXIT", NamedTextColor.RED, TextDecoration.BOLD), 3f, p));
        List<String> farm = RateManager.describe(l.rates(), 6);
        if (!farm.isEmpty()) {
            String text = "Produces per hour\n(seller-tested)\n" + String.join("\n", farm);
            s.displays.add(spawnText(world, s.exit.clone().add(4.2, 2.4, 0),
                    Component.text(text, NamedTextColor.GOLD), 1.6f, p));
        }

        Component buy = Component.text("[Buy for " + plugin.money(l.price()) + "]",
                        NamedTextColor.GREEN, TextDecoration.BOLD)
                .clickEvent(ClickEvent.runCommand("/buildify buy"))
                .hoverEvent(HoverEvent.showText(Component.text("Click to buy this build")));
        Component exit = Component.text("[Exit]", NamedTextColor.RED, TextDecoration.BOLD)
                .clickEvent(ClickEvent.runCommand("/buildify exit"))
                .hoverEvent(HoverEvent.showText(Component.text("Click to leave the preview")));
        Msg.info(p, "Previewing \"" + l.name() + "\". You can't build here, but you can test the farm. "
                + "Walk into the red EXIT portal behind you to leave.");
        p.sendMessage(buy.append(Component.text("  ")).append(exit));
    }

    private TextDisplay spawnText(World world, Location loc, Component text, float scale, Player viewer) {
        TextDisplay display = world.spawn(loc, TextDisplay.class, td -> {
            td.text(text);
            td.setBillboard(Display.Billboard.CENTER);
            td.setVisibleByDefault(false);
            td.setPersistent(false);
            td.setTransformation(new Transformation(new Vector3f(0, 0, 0), new AxisAngle4f(0, 0, 0, 1),
                    new Vector3f(scale, scale, scale), new AxisAngle4f(0, 0, 0, 1)));
        });
        viewer.showEntity(plugin, display);
        return display;
    }

    // ---------------------------------------------------------------- exit

    public void exit(Player p) {
        Session s = sessions.get(p.getUniqueId());
        if (s != null) finish(s, p, false);
    }

    public void onQuit(Player p) {
        Session s = sessions.get(p.getUniqueId());
        if (s != null) finish(s, p, false);
    }

    private void finish(Session s, Player p, boolean instant) {
        sessions.remove(s.playerId);
        if (s.paste != null) s.paste.cancel();
        for (TextDisplay d : s.displays) {
            if (d.isValid()) d.remove();
        }

        if (p != null) {
            for (Player other : Bukkit.getOnlinePlayers()) {
                if (other.equals(p)) continue;
                other.showPlayer(plugin, p);
                other.listPlayer(p);
            }
            try {
                s.saved.apply(p);
                stateFile(s.playerId).delete();
                if (!instant && plugin.isEnabled()) {
                    SavedState st = s.saved;
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        if (p.isOnline()) st.reapplyFlight(p);
                    }, 2L);
                }
            } catch (Exception ex) {
                // The state file stays on disk, so the next join restores the player.
                plugin.getLogger().log(Level.WARNING, "Could not restore " + p.getName(), ex);
            }
        }

        int[] region = slotRegions.get(s.slot);
        World world = s.spawn.getWorld();
        if (region != null && world != null) startClear(world, s.slot, region, instant);
    }

    /** Server stopping: put everyone back and clean up right now. */
    public void shutdown() {
        for (Session s : new ArrayList<>(sessions.values())) {
            finish(s, Bukkit.getPlayer(s.playerId), true);
        }
        for (ClearJob job : new ArrayList<>(clearJobs)) job.finishNow();
        clearJobs.clear();
    }

    // ---------------------------------------------------------------- join / hide

    public void onJoin(Player joiner) {
        // Previewing players stay invisible and out of the tab list for newcomers.
        for (Session s : sessions.values()) {
            Player prev = Bukkit.getPlayer(s.playerId);
            if (prev == null || prev.equals(joiner)) continue;
            joiner.hidePlayer(plugin, prev);
            joiner.unlistPlayer(prev);
        }
        // Crash recovery: a saved state with no live session means the player was stranded.
        if (!sessions.containsKey(joiner.getUniqueId()) && stateFile(joiner.getUniqueId()).exists()) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> restoreState(joiner), 2L);
        }
    }

    private void hideFromOthers(Player p) {
        for (Player other : Bukkit.getOnlinePlayers()) {
            if (other.equals(p)) continue;
            other.hidePlayer(plugin, p);
            other.unlistPlayer(p);
        }
    }

    // ---------------------------------------------------------------- tick

    private void tick() {
        clearJobs.removeIf(TickJob::isFinished);
        World timeWorld = null;
        for (Session s : new ArrayList<>(sessions.values())) {
            timeWorld = s.spawn.getWorld();
            Player p = Bukkit.getPlayer(s.playerId);
            if (p == null || !p.isOnline()) {
                finish(s, null, false);
                continue;
            }
            if (!p.getWorld().equals(s.spawn.getWorld())) {
                finish(s, p, false);
                continue;
            }
            Location loc = p.getLocation();
            if (loc.distanceSquared(s.center) > s.maxDistSq || loc.getY() < s.spawn.getY() - 20) {
                p.teleport(s.spawn);
                Msg.info(p, "You went too far. Back to the preview!");
                continue;
            }
            double dx = loc.getX() - s.exit.getX();
            double dz = loc.getZ() - s.exit.getZ();
            double dy = loc.getY() - s.exit.getY();
            if (dx * dx + dz * dz < 1.8 * 1.8 && dy > -1 && dy < 3) {
                Msg.info(p, "Leaving the preview.");
                finish(s, p, false);
                continue;
            }
            drawPortal(p, s.exit.clone().add(0, 1.8, 0));
        }
        if (timeWorld != null) timeWorld.setTime(6000);
    }

    private void drawPortal(Player p, Location c) {
        for (int i = 0; i < 24; i++) {
            double a = Math.PI * 2 * i / 24.0;
            p.spawnParticle(Particle.DUST, c.getX() + Math.cos(a) * 1.3, c.getY() + Math.sin(a) * 1.7, c.getZ(),
                    1, 0, 0, 0, 0, RED_DUST);
        }
        p.spawnParticle(Particle.PORTAL, c.getX(), c.getY(), c.getZ(), 12, 0.6, 1.2, 0.05, 0.2);
    }

    // ---------------------------------------------------------------- crash recovery

    private File stateFile(UUID id) {
        return new File(stateDir, id + ".yml");
    }

    private void restoreState(Player p) {
        File f = stateFile(p.getUniqueId());
        if (!p.isOnline() || sessions.containsKey(p.getUniqueId())) return;
        SavedState st = SavedState.read(f);
        if (st == null) return;
        try {
            st.apply(p);
            f.delete();
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (p.isOnline()) st.reapplyFlight(p);
            }, 2L);
            Msg.info(p, "You were restored after an interrupted preview.");
        } catch (Exception ex) {
            plugin.getLogger().log(Level.WARNING, "Could not restore " + p.getName(), ex);
        }
    }
}
